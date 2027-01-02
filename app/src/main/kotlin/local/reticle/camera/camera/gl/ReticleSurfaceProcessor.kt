package local.reticle.camera.camera.gl

import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import android.view.Surface
import androidx.camera.core.CameraEffect
import androidx.camera.core.SurfaceOutput
import androidx.camera.core.SurfaceProcessor
import androidx.camera.core.SurfaceRequest
import local.reticle.camera.camera.CubeLut
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.Executor

/**
 * Live GPU CameraX SurfaceProcessor using OpenGL ES 2.0.
 * Renders the exact same shader to BOTH the viewfinder Preview AND the recorded VideoCapture MP4.
 *
 * Effect modes:
 * 0 = OFF, 1 = B&W, 2 = WARM, 3 = COOL, 4 = VINTAGE, 5 = CINEMATIC, 6 = 3D .cube LUT
 */
class ReticleSurfaceProcessor : SurfaceProcessor {

  private val glThread = HandlerThread("ReticleGL", Process.THREAD_PRIORITY_DISPLAY).apply { start() }
  private val glHandler = Handler(glThread.looper)
  val glExecutor: Executor = Executor { cmd ->
    if (!released) glHandler.post(cmd)
  }

  @Volatile private var released = false
  @Volatile private var effectMode: Int = 0
  @Volatile private var effectStrength: Float = 1.0f
  @Volatile private var pendingLut: CubeLut? = null
  @Volatile private var lutDirty: Boolean = false

  private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
  private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
  private var eglConfig: EGLConfig? = null
  private var pbufferSurface: EGLSurface = EGL14.EGL_NO_SURFACE

  private var programId = 0
  private var inputTexId = 0
  private var lutTexId = 0
  private var lutSizeUniformVal = 0f

  private var uTexMatrixLoc = 0
  private var uEffectModeLoc = 0
  private var uStrengthLoc = 0
  private var uLutSizeLoc = 0
  private var uLutTexLoc = 0
  private var aPosLoc = 0
  private var aTexLoc = 0

  private var inputSurfaceTexture: SurfaceTexture? = null
  private var inputSurface: Surface? = null
  private var inputRequestCount = 0

  private val outputSurfaces = LinkedHashMap<SurfaceOutput, OutputTarget>()
  private val baseMatrix = FloatArray(16)
  private val finalMatrix = FloatArray(16)

  private data class OutputTarget(
    val surface: Surface,
    val eglSurface: EGLSurface,
  )

  private val quadVertices: FloatBuffer = ByteBuffer
    .allocateDirect(8 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
      put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f))
      position(0)
    }

  private val quadTexCoords: FloatBuffer = ByteBuffer
    .allocateDirect(8 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
      put(floatArrayOf(0f, 0f, 1f, 0f, 0f, 1f, 1f, 1f))
      position(0)
    }

  fun setEffect(mode: Int, strength: Float, lut: CubeLut?) {
    effectMode = mode
    effectStrength = strength.coerceIn(0f, 1f)
    if (lut != null && lut !== pendingLut) {
      pendingLut = lut
      lutDirty = true
    } else if (lut == null && mode != MODE_LUT) {
      // Keep last uploaded LUT until another is chosen.
    }
  }

  override fun onInputSurface(request: SurfaceRequest) {
    if (released) {
      request.willNotProvideSurface()
      return
    }
    glHandler.post {
      ensureGlReady()
      inputRequestCount++

      val st = SurfaceTexture(inputTexId)
      st.setDefaultBufferSize(request.resolution.width, request.resolution.height)
      val surface = Surface(st)

      st.setOnFrameAvailableListener({ renderFrame() }, glHandler)
      inputSurfaceTexture?.release()
      inputSurface?.release()
      inputSurfaceTexture = st
      inputSurface = surface

      request.provideSurface(surface, glExecutor) {
        glHandler.post {
          st.setOnFrameAvailableListener(null)
          surface.release()
          st.release()
          if (inputSurfaceTexture === st) {
            inputSurfaceTexture = null
            inputSurface = null
          }
          inputRequestCount--
          if (released && inputRequestCount <= 0 && outputSurfaces.isEmpty()) {
            releaseGlInternal()
          }
        }
      }
    }
  }

  override fun onOutputSurface(surfaceOutput: SurfaceOutput) {
    if (released) {
      surfaceOutput.close()
      return
    }
    glHandler.post {
      ensureGlReady()
      val surface = surfaceOutput.getSurface(glExecutor) {
        glHandler.post {
          outputSurfaces.remove(surfaceOutput)?.let { target ->
            EGL14.eglDestroySurface(eglDisplay, target.eglSurface)
          }
          surfaceOutput.close()
        }
      }
      val eglSurface = createWindowSurface(surface)
      outputSurfaces[surfaceOutput] = OutputTarget(surface, eglSurface)
    }
  }

  private fun renderFrame() {
    val st = inputSurfaceTexture ?: return
    if (eglDisplay === EGL14.EGL_NO_DISPLAY) return

    runCatching { st.updateTexImage() }.onFailure { return }
    st.getTransformMatrix(baseMatrix)

    if (lutDirty) {
      uploadPendingLut()
      lutDirty = false
    }

    val timestampNs = st.timestamp
    val mode = effectMode
    val strength = effectStrength
    val useLut = mode == MODE_LUT

    var lastBoundSurface: EGLSurface = EGL14.EGL_NO_SURFACE
    for ((output, target) in outputSurfaces.entries) {
      if (target.eglSurface !== lastBoundSurface) {
        if (!EGL14.eglMakeCurrent(eglDisplay, target.eglSurface, target.eglSurface, eglContext)) {
          continue
        }
        lastBoundSurface = target.eglSurface
      }
      output.updateTransformMatrix(finalMatrix, baseMatrix)

      GLES20.glViewport(0, 0, output.size.width, output.size.height)
      GLES20.glUseProgram(programId)

      GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
      GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, inputTexId)

      if (useLut) {
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, lutTexId)
        GLES20.glUniform1i(uLutTexLoc, 1)
        GLES20.glUniform1f(uLutSizeLoc, lutSizeUniformVal)
      }

      GLES20.glUniformMatrix4fv(uTexMatrixLoc, 1, false, finalMatrix, 0)
      GLES20.glUniform1i(uEffectModeLoc, mode)
      GLES20.glUniform1f(uStrengthLoc, strength)

      GLES20.glEnableVertexAttribArray(aPosLoc)
      GLES20.glVertexAttribPointer(aPosLoc, 2, GLES20.GL_FLOAT, false, 0, quadVertices)
      GLES20.glEnableVertexAttribArray(aTexLoc)
      GLES20.glVertexAttribPointer(aTexLoc, 2, GLES20.GL_FLOAT, false, 0, quadTexCoords)

      GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

      if (timestampNs > 0L) {
        EGLExt.eglPresentationTimeANDROID(eglDisplay, target.eglSurface, timestampNs)
      }
      EGL14.eglSwapBuffers(eglDisplay, target.eglSurface)
    }
  }

  private fun ensureGlReady() {
    if (eglDisplay !== EGL14.EGL_NO_DISPLAY) return

    eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
    val version = IntArray(2)
    EGL14.eglInitialize(eglDisplay, version, 0, version, 1)

    val configAttribs = intArrayOf(
      EGL14.EGL_RED_SIZE, 8,
      EGL14.EGL_GREEN_SIZE, 8,
      EGL14.EGL_BLUE_SIZE, 8,
      EGL14.EGL_ALPHA_SIZE, 8,
      EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
      EGL_RECORDABLE_ANDROID, 1,
      EGL14.EGL_NONE,
    )
    val configs = arrayOfNulls<EGLConfig>(1)
    val numConfigs = IntArray(1)
    EGL14.eglChooseConfig(eglDisplay, configAttribs, 0, configs, 0, 1, numConfigs, 0)
    eglConfig = configs[0] ?: error("No EGL config found.")

    val ctxAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
    eglContext = EGL14.eglCreateContext(eglDisplay, eglConfig, EGL14.EGL_NO_CONTEXT, ctxAttribs, 0)

    val pbAttribs = intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE)
    pbufferSurface = EGL14.eglCreatePbufferSurface(eglDisplay, eglConfig, pbAttribs, 0)
    EGL14.eglMakeCurrent(eglDisplay, pbufferSurface, pbufferSurface, eglContext)

    programId = buildProgram(VERTEX_SHADER, FRAGMENT_SHADER)
    aPosLoc = GLES20.glGetAttribLocation(programId, "aPosition")
    aTexLoc = GLES20.glGetAttribLocation(programId, "aTexCoord")
    uTexMatrixLoc = GLES20.glGetUniformLocation(programId, "uTexMatrix")
    uEffectModeLoc = GLES20.glGetUniformLocation(programId, "uEffectMode")
    uStrengthLoc = GLES20.glGetUniformLocation(programId, "uStrength")
    uLutSizeLoc = GLES20.glGetUniformLocation(programId, "uLutSize")
    uLutTexLoc = GLES20.glGetUniformLocation(programId, "uLutTexture")

    val texIds = IntArray(2)
    GLES20.glGenTextures(2, texIds, 0)
    inputTexId = texIds[0]
    lutTexId = texIds[1]

    GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, inputTexId)
    GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
    GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
    GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
    GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)

    // Initialize 2x2x2 identity 3D LUT atlas so texture unit 1 is always valid.
    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, lutTexId)
    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
    uploadIdentityLut()
  }

  private fun uploadIdentityLut() {
    val size = 2
    val bytes = ByteBuffer.allocateDirect(size * size * size * 4).order(ByteOrder.nativeOrder())
    for (g in 0 until size) {
      for (b in 0 until size) {
        for (r in 0 until size) {
          bytes.put((r * 255).toByte())
          bytes.put((g * 255).toByte())
          bytes.put((b * 255).toByte())
          bytes.put(255.toByte())
        }
      }
    }
    bytes.position(0)
    GLES20.glTexImage2D(
      GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA,
      size * size, size, 0,
      GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, bytes,
    )
    lutSizeUniformVal = size.toFloat()
  }

  private fun uploadPendingLut() {
    val lut = pendingLut ?: return
    val buf = lut.toAtlasRgbaBytes()
    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, lutTexId)
    GLES20.glTexImage2D(
      GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA,
      lut.size * lut.size, lut.size, 0,
      GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buf,
    )
    lutSizeUniformVal = lut.size.toFloat()
  }

  private fun createWindowSurface(surface: Surface): EGLSurface {
    val attribs = intArrayOf(EGL14.EGL_NONE)
    return EGL14.eglCreateWindowSurface(eglDisplay, eglConfig, surface, attribs, 0)
  }

  fun release() {
    if (released) return
    released = true
    glHandler.post {
      outputSurfaces.forEach { (out, target) ->
        runCatching { EGL14.eglDestroySurface(eglDisplay, target.eglSurface) }
        runCatching { out.close() }
      }
      outputSurfaces.clear()
      inputSurfaceTexture?.setOnFrameAvailableListener(null)
      inputSurface?.release()
      inputSurfaceTexture?.release()
      inputSurface = null
      inputSurfaceTexture = null
      releaseGlInternal()
      glThread.quitSafely()
    }
  }

  private fun releaseGlInternal() {
    if (eglDisplay !== EGL14.EGL_NO_DISPLAY) {
      EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
      if (pbufferSurface !== EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(eglDisplay, pbufferSurface)
      if (programId != 0) GLES20.glDeleteProgram(programId)
      if (inputTexId != 0) GLES20.glDeleteTextures(2, intArrayOf(inputTexId, lutTexId), 0)
      if (eglContext !== EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(eglDisplay, eglContext)
      EGL14.eglTerminate(eglDisplay)
    }
    eglDisplay = EGL14.EGL_NO_DISPLAY
    eglContext = EGL14.EGL_NO_CONTEXT
    pbufferSurface = EGL14.EGL_NO_SURFACE
    programId = 0
    inputTexId = 0
    lutTexId = 0
  }

  private fun buildProgram(vsSource: String, fsSource: String): Int {
    val vs = compileShader(GLES20.GL_VERTEX_SHADER, vsSource)
    val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fsSource)
    val prog = GLES20.glCreateProgram()
    GLES20.glAttachShader(prog, vs)
    GLES20.glAttachShader(prog, fs)
    GLES20.glLinkProgram(prog)
    GLES20.glDeleteShader(vs)
    GLES20.glDeleteShader(fs)
    return prog
  }

  private fun compileShader(type: Int, source: String): Int {
    val shader = GLES20.glCreateShader(type)
    GLES20.glShaderSource(shader, source)
    GLES20.glCompileShader(shader)
    return shader
  }

  companion object {
    const val MODE_NONE = 0
    const val MODE_BW = 1
    const val MODE_WARM = 2
    const val MODE_COOL = 3
    const val MODE_VINTAGE = 4
    const val MODE_CINEMATIC = 5
    const val MODE_LUT = 6

    private const val EGL_RECORDABLE_ANDROID = 0x3142

    private const val VERTEX_SHADER = """
      attribute vec4 aPosition;
      attribute vec4 aTexCoord;
      uniform mat4 uTexMatrix;
      varying vec2 vTexCoord;
      void main() {
        gl_Position = aPosition;
        vTexCoord = (uTexMatrix * aTexCoord).xy;
      }
    """

    private const val FRAGMENT_SHADER = """
      #extension GL_OES_EGL_image_external : require
      precision mediump float;
      varying vec2 vTexCoord;
      uniform samplerExternalOES sTexture;
      uniform sampler2D uLutTexture;
      uniform int uEffectMode;
      uniform float uStrength;
      uniform float uLutSize;

      vec3 applyLut3D(vec3 c) {
        float sz = max(uLutSize, 2.0);
        float maxIdx = sz - 1.0;
        float bScaled = c.b * maxIdx;
        float b0 = floor(bScaled);
        float b1 = min(b0 + 1.0, maxIdx);
        float bf = bScaled - b0;

        float tileWidth = 1.0 / sz;
        float rOffset = (c.r * maxIdx + 0.5) / (sz * sz);
        float gCoord = (c.g * maxIdx + 0.5) / sz;

        vec2 uv0 = vec2(b0 * tileWidth + rOffset, gCoord);
        vec2 uv1 = vec2(b1 * tileWidth + rOffset, gCoord);
        vec3 col0 = texture2D(uLutTexture, uv0).rgb;
        vec3 col1 = texture2D(uLutTexture, uv1).rgb;
        return mix(col0, col1, bf);
      }

      void main() {
        vec4 src = texture2D(sTexture, vTexCoord);
        vec3 c = src.rgb;
        if (uEffectMode == 0 || uStrength <= 0.005) {
          gl_FragColor = src;
          return;
        }
        vec3 outC = c;
        if (uEffectMode == 1) {
          float luma = dot(c, vec3(0.299, 0.587, 0.114));
          float k = clamp((luma - 0.5) * 1.18 + 0.5, 0.0, 1.0);
          outC = vec3(k);
        } else if (uEffectMode == 2) {
          outC = clamp(vec3(c.r * 1.09 + 0.03, c.g * 1.02 + 0.01, c.b * 0.86), 0.0, 1.0);
        } else if (uEffectMode == 3) {
          outC = clamp(vec3(c.r * 0.88, c.g * 1.01, c.b * 1.12 + 0.03), 0.0, 1.0);
        } else if (uEffectMode == 4) {
          vec3 sep = vec3(
            dot(c, vec3(0.393, 0.769, 0.189)),
            dot(c, vec3(0.349, 0.686, 0.168)),
            dot(c, vec3(0.272, 0.534, 0.131))
          );
          outC = clamp(vec3(
            sep.r * 0.84 + c.r * 0.16 + 0.05,
            sep.g * 0.84 + c.g * 0.16 + 0.04,
            sep.b * 0.78 + c.b * 0.22 + 0.05
          ), 0.0, 1.0);
        } else if (uEffectMode == 5) {
          float luma = dot(c, vec3(0.299, 0.587, 0.114));
          float sh = clamp(1.0 - luma, 0.0, 1.0);
          float hi = clamp(luma, 0.0, 1.0);
          outC = clamp(vec3(
            (c.r - 0.5) * 1.12 + 0.5 + hi * 0.07 - sh * 0.05,
            (c.g - 0.5) * 1.08 + 0.5 + sh * 0.02,
            (c.b - 0.5) * 1.08 + 0.5 + sh * 0.08 - hi * 0.05
          ), 0.0, 1.0);
        } else if (uEffectMode == 6) {
          outC = clamp(applyLut3D(c), 0.0, 1.0);
        }
        gl_FragColor = vec4(mix(c, outC, uStrength), src.a);
      }
    """
  }
}

class ReticleCameraEffect(
  val processor: ReticleSurfaceProcessor,
) : CameraEffect(
  PREVIEW or VIDEO_CAPTURE,
  processor.glExecutor,
  processor,
  { /* surface error listener */ },
)
