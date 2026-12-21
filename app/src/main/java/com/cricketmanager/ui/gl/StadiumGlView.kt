package com.cricketmanager.ui.gl

import android.annotation.SuppressLint
import android.content.Context
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.os.SystemClock
import android.view.MotionEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.cricketmanager.model.FieldPreset
import com.cricketmanager.model.JerseyKit
import com.cricketmanager.model.WagonShot
import com.cricketmanager.model.WeatherCondition
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

enum class Camera3DMode(val label: String) {
    BROADCAST("3D"),
    BOWLER("BOWL"),
    HAWKEYE("HAWK")
}

data class StadiumGlSceneData(
    val cameraMode: Camera3DMode,
    val animationSeq: Long,
    val deliveryTrajXyz: FloatArray?,
    val deliveryPointCount: Int,
    val shotTrajXyz: FloatArray?,
    val shotPointCount: Int,
    val wagonShots: List<WagonShot>,
    val fieldPreset: FieldPreset,
    val battingKit: JerseyKit,
    val bowlingKit: JerseyKit,
    val weather: WeatherCondition,
    val pitchWear: Int,
    val rainActive: Boolean,
    val lastRuns: Int,
    val lastIsWicket: Boolean,
    val bounceX: Float,
    val bounceZ: Float
)

@SuppressLint("ClickableViewAccessibility")
class StadiumGlSurfaceView(context: Context) : GLSurfaceView(context) {
    private val renderer: StadiumGlRenderer
    private var lastTouchX = 0f

    init {
        setEGLContextClientVersion(3)
        setEGLConfigChooser(8, 8, 8, 8, 16, 0)
        preserveEGLContextOnPause = true
        renderer = StadiumGlRenderer()
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    fun updateScene(data: StadiumGlSceneData) {
        renderer.pushSceneData(data)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastTouchX = event.x
                parent?.requestDisallowInterceptTouchEvent(true)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.x - lastTouchX
                lastTouchX = event.x
                renderer.addOrbitYaw(dx * 0.35f)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
            }
        }
        return super.onTouchEvent(event)
    }
}

private class StadiumGlRenderer : GLSurfaceView.Renderer {
    @Volatile private var scene: StadiumGlSceneData? = null
    @Volatile private var userYawDeg = 0f
    private var lastSeqSeen = -1L
    private var animStartMs = 0L
    private var startClockMs = SystemClock.uptimeMillis()

    // Smoothly interpolated fielder world coordinates (9 fielders)
    private val fielderX = FloatArray(9) { FieldPreset.POWERPLAY_RING.dots[it].x * 28f }
    private val fielderZ = FloatArray(9) { FieldPreset.POWERPLAY_RING.dots[it].y * 28f }

    private var turfProg = 0
    private var meshProg = 0
    private var lineProg = 0

    private lateinit var quadBuf: FloatBuffer
    private lateinit var cubeBuf: FloatBuffer
    private lateinit var lineBuf: FloatBuffer
    private val lineScratch = FloatArray(1024 * 3)

    private val proj = FloatArray(16)
    private val view = FloatArray(16)
    private val vp = FloatArray(16)
    private val model = FloatArray(16)
    private val mvp = FloatArray(16)

    private val sparks = Array(36) {
        floatArrayOf(
            (it * (2f * PI.toFloat() / 36f)) + Random.nextFloat() * 0.15f,
            3.5f + Random.nextFloat() * 7.0f,
            2.5f + Random.nextFloat() * 6.5f
        )
    }

    fun pushSceneData(data: StadiumGlSceneData) {
        scene = data
    }

    fun addOrbitYaw(deltaDeg: Float) {
        userYawDeg = (userYawDeg + deltaDeg).coerceIn(-160f, 160f)
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glClearColor(0.024f, 0.045f, 0.09f, 1.0f)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)

        turfProg = buildProgram(StadiumShaders.TURF_VERT, StadiumShaders.TURF_FRAG)
        meshProg = buildProgram(StadiumShaders.MESH_VERT, StadiumShaders.MESH_FRAG)
        lineProg = buildProgram(StadiumShaders.LINE_VERT, StadiumShaders.LINE_FRAG)

        val R = 40f
        quadBuf = toBuffer(
            floatArrayOf(
                -R, 0f, -R,   R, 0f, -R,   R, 0f,  R,
                -R, 0f, -R,   R, 0f,  R,  -R, 0f,  R
            )
        )
        cubeBuf = toBuffer(buildLitCube())
        lineBuf = ByteBuffer.allocateDirect(lineScratch.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        val h = max(1, height)
        GLES30.glViewport(0, 0, width, h)
        Matrix.perspectiveM(proj, 0, 48f, width.toFloat() / h.toFloat(), 0.5f, 180f)
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        val data = scene ?: return
        val nowMs = SystemClock.uptimeMillis()
        val tSec = (nowMs - startClockMs) / 1000f

        if (data.animationSeq != lastSeqSeen) {
            lastSeqSeen = data.animationSeq
            animStartMs = nowMs
        }
        val animElapsed = ((nowMs - animStartMs) / 1000f).coerceIn(0f, 3.2f)
        val ballProgress = (animElapsed / 1.45f).coerceIn(0f, 1f)

        // Smoothly interpolate all 9 3D fielders to active preset
        data.fieldPreset.dots.forEachIndexed { idx, dot ->
            if (idx < 9) {
                val tx = dot.x * 29f
                val tz = -dot.y * 29f // align field coordinates with -Z batting end
                fielderX[idx] += (tx - fielderX[idx]) * 0.10f
                fielderZ[idx] += (tz - fielderZ[idx]) * 0.10f
            }
        }

        // Camera selection: Broadcast Orbit / Bowler's End / Hawk-Eye Tracking
        val camYawRad = (userYawDeg * PI / 180.0).toFloat()
        val camX: Float
        val camY: Float
        val camZ: Float
        val lookX: Float
        val lookY: Float
        val lookZ: Float

        when (data.cameraMode) {
            Camera3DMode.HAWKEYE -> {
                val dolly = sin(tSec * 0.55f) * 2.2f
                camX = sin(camYawRad) * 9.5f + dolly * 0.4f
                camY = 4.6f
                camZ = 14.5f * cos(camYawRad) - 2.0f
                lookX = 0f
                lookY = 0.55f
                lookZ = -6.5f
            }
            Camera3DMode.BOWLER -> {
                camX = sin(camYawRad) * 14f
                camY = 7.2f
                camZ = 22.5f * cos(camYawRad)
                lookX = 0f
                lookY = 0.6f
                lookZ = -6.5f
            }
            Camera3DMode.BROADCAST -> {
                val gentle = sin(tSec * 0.25f) * 8f * (PI.toFloat() / 180f)
                val ang = camYawRad + gentle
                camX = sin(ang) * 32f
                camY = 21.5f
                camZ = cos(ang) * 38f
                lookX = 0f
                lookY = 0.4f
                lookZ = -2.5f
            }
        }

        Matrix.setLookAtM(view, 0, camX, camY, camZ, lookX, lookY, lookZ, 0f, 1f, 0f)
        Matrix.multiplyMM(vp, 0, proj, 0, view, 0)

        // 1. Procedural GLSL Stadium Turf & Pitch
        val ropeR: Float
        val ropeG: Float
        val ropeB: Float
        if (ballProgress > 0.55f && data.lastRuns == 6) {
            ropeR = 0.96f; ropeG = 0.77f; ropeB = 0.32f
        } else if (ballProgress > 0.55f && data.lastRuns == 4) {
            ropeR = 0.13f; ropeG = 0.85f; ropeB = 0.48f
        } else if (ballProgress > 0.45f && data.lastIsWicket) {
            ropeR = 0.94f; ropeG = 0.26f; ropeB = 0.26f
        } else {
            ropeR = 0.88f; ropeG = 0.94f; ropeB = 0.96f
        }

        GLES30.glUseProgram(turfProg)
        GLES30.glUniformMatrix4fv(GLES30.glGetUniformLocation(turfProg, "uMvp"), 1, false, vp, 0)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(turfProg, "uTime"), tSec)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(turfProg, "uRadius"), 33.5f)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(turfProg, "uRain"), if (data.rainActive) 1f else 0f)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(turfProg, "uPitchWear"), data.pitchWear.toFloat())
        GLES30.glUniform3f(GLES30.glGetUniformLocation(turfProg, "uRopeColor"), ropeR, ropeG, ropeB)
        GLES30.glUniform3f(GLES30.glGetUniformLocation(turfProg, "uCamPos"), camX, camY, camZ)

        quadBuf.position(0)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 12, quadBuf)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 6)
        GLES30.glDisableVertexAttribArray(0)

        // 2. Lit 3D Mesh Objects (Bowl ring, 4 floodlight towers, stumps, flying bails, 9 fielders, bowler, batter, ball)
        GLES30.glUseProgram(meshProg)
        val uMvp = GLES30.glGetUniformLocation(meshProg, "uMvp")
        val uModel = GLES30.glGetUniformLocation(meshProg, "uModel")
        val uCol = GLES30.glGetUniformLocation(meshProg, "uColor")
        val uCam = GLES30.glGetUniformLocation(meshProg, "uCamPos")
        val uEmi = GLES30.glGetUniformLocation(meshProg, "uEmissive")
        GLES30.glUniform3f(uCam, camX, camY, camZ)
        GLES30.glUniformMatrix4fv(uMvp, 1, false, vp, 0)

        cubeBuf.position(0)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 24, cubeBuf)
        cubeBuf.position(3)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, 24, cubeBuf)

        fun drawBox(x: Float, y: Float, z: Float, sx: Float, sy: Float, sz: Float, r: Float, g: Float, b: Float, emi: Float = 0f, rotZ: Float = 0f) {
            Matrix.setIdentityM(model, 0)
            Matrix.translateM(model, 0, x, y, z)
            if (rotZ != 0f) Matrix.rotateM(model, 0, rotZ, 0f, 0f, 1f)
            Matrix.scaleM(model, 0, sx, sy, sz)
            GLES30.glUniformMatrix4fv(uModel, 1, false, model, 0)
            GLES30.glUniform3f(uCol, r, g, b)
            GLES30.glUniform1f(uEmi, emi)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 36)
        }

        // Stadium stand rim segments (24 segments forming oval bowl)
        val homeCol = hexToRgb(data.battingKit.primaryHex)
        val bowlCol = hexToRgb(data.bowlingKit.primaryHex)
        for (i in 0 until 24) {
            val a = i * (2f * PI.toFloat() / 24f)
            val sx = cos(a) * 35.8f
            val sz = sin(a) * 35.8f
            val tint = if (i % 2 == 0) 0.14f else 0.20f
            drawBox(sx, 2.3f, sz, 4.4f, 4.6f, 4.4f, tint * 0.7f, tint * 0.9f, tint * 1.4f, 0.05f)
            // Illuminated LED stadium tier strip
            drawBox(sx * 0.95f, 4.7f, sz * 0.95f, 2.8f, 0.35f, 2.8f, ropeR, ropeG, ropeB, 0.7f)
        }

        // 4 Tall Floodlight Towers
        val towers = arrayOf(
            floatArrayOf(-30f, -30f), floatArrayOf(30f, -30f),
            floatArrayOf(-30f, 30f), floatArrayOf(30f, 30f)
        )
        for (tw in towers) {
            drawBox(tw[0], 10f, tw[1], 1.1f, 20f, 1.1f, 0.35f, 0.42f, 0.52f)
            drawBox(tw[0], 20.5f, tw[1], 4.2f, 1.9f, 1.8f, 0.96f, 0.98f, 1.0f, 1.2f)
        }

        // 3D Stumps (Bowler end + Batter end with shatter/flying bail animation on wicket!)
        val wktHit = data.lastIsWicket && ballProgress > 0.45f
        val shatterT = if (wktHit) ((ballProgress - 0.45f) * 2.1f).coerceIn(0f, 1f) else 0f
        for (s in -1..1) {
            val ox = s * 0.11f
            // Bowler end stumps
            drawBox(ox, 0.42f, 10.06f, 0.055f, 0.84f, 0.055f, 0.95f, 0.82f, 0.42f)
            // Batter end stumps (tilt + flash red on wicket!)
            val tilt = if (wktHit) s * 48f * shatterT else 0f
            val sr = if (wktHit) 0.98f else 0.96f
            val sg = if (wktHit) 0.25f else 0.84f
            val sb = if (wktHit) 0.25f else 0.45f
            drawBox(ox + shatterT * s * 0.18f, 0.42f - shatterT * 0.08f, -10.06f - shatterT * 0.4f, 0.065f, 0.85f, 0.065f, sr, sg, sb, if (wktHit) 0.8f else 0.1f, rotZ = tilt)
        }
        // LED Bails
        if (wktHit) {
            drawBox(-0.2f - shatterT * 0.8f, 0.9f + sin(shatterT * PI.toFloat()) * 1.4f, -10.3f - shatterT * 1.5f, 0.18f, 0.05f, 0.05f, 1f, 0.2f, 0.2f, 1.4f, rotZ = shatterT * 240f)
            drawBox(0.2f + shatterT * 0.9f, 0.9f + sin(shatterT * PI.toFloat()) * 1.2f, -10.4f - shatterT * 1.2f, 0.18f, 0.05f, 0.05f, 1f, 0.8f, 0.2f, 1.4f, rotZ = -shatterT * 210f)
        } else {
            drawBox(0f, 0.86f, -10.06f, 0.28f, 0.045f, 0.045f, 0.98f, 0.90f, 0.55f, 0.25f)
        }

        // 9 Animated 3D Fielders (jersey torso + head!)
        for (i in 0 until 9) {
            val fx = fielderX[i]
            val fz = fielderZ[i]
            drawBox(fx, 0.85f, fz, 0.85f, 1.2f, 0.65f, bowlCol[0], bowlCol[1], bowlCol[2], 0.1f)
            drawBox(fx, 1.75f, fz, 0.45f, 0.45f, 0.45f, 0.94f, 0.78f, 0.65f)
        }

        // Bowler Pawn (running in during delivery!)
        val runUpZ = if (ballProgress < 0.22f) (1f - ballProgress / 0.22f) * 4.5f else 0f
        drawBox(0.35f, 0.95f, 10.6f + runUpZ, 0.95f, 1.35f, 0.70f, bowlCol[0], bowlCol[1], bowlCol[2], 0.2f)
        drawBox(0.35f, 1.92f, 10.6f + runUpZ, 0.50f, 0.50f, 0.50f, 0.96f, 0.80f, 0.66f)

        // Batter Pawn + Helmet + Bat
        drawBox(0.28f, 0.95f, -8.84f, 0.95f, 1.35f, 0.72f, homeCol[0], homeCol[1], homeCol[2], 0.25f)
        drawBox(0.28f, 1.95f, -8.84f, 0.52f, 0.52f, 0.52f, homeCol[0] * 0.85f, homeCol[1] * 0.85f, homeCol[2] * 0.85f)
        val swingAngle = if (ballProgress in 0.40f..0.62f) ((ballProgress - 0.40f) / 0.22f) * 95f else 18f
        drawBox(-0.32f, 0.82f, -8.72f, 0.16f, 1.1f, 0.26f, 0.95f, 0.82f, 0.62f, rotZ = swingAngle)

        // Animated 3D Cricket Ball riding the exact C++20 RK4 curve!
        if (data.deliveryTrajXyz != null && data.deliveryPointCount >= 2 && ballProgress <= 0.48f) {
            val u = (ballProgress / 0.48f).coerceIn(0f, 1f)
            val idx = ((data.deliveryPointCount - 1) * u).toInt().coerceIn(0, data.deliveryPointCount - 1)
            val bx = data.deliveryTrajXyz[idx * 3 + 0]
            val by = data.deliveryTrajXyz[idx * 3 + 1]
            val bz = data.deliveryTrajXyz[idx * 3 + 2]
            drawBox(bx, max(0.22f, by), bz, 0.36f, 0.36f, 0.36f, 0.99f, 0.99f, 1.0f, 0.9f)
        } else if (data.shotTrajXyz != null && data.shotPointCount >= 2 && ballProgress in 0.48f..0.99f) {
            val u = ((ballProgress - 0.48f) / 0.52f).coerceIn(0f, 1f)
            val idx = ((data.shotPointCount - 1) * u).toInt().coerceIn(0, data.shotPointCount - 1)
            val bx = data.shotTrajXyz[idx * 3 + 0] * 0.32f
            val by = data.shotTrajXyz[idx * 3 + 1] * 0.55f
            val bz = (-8.84f) + (data.shotTrajXyz[idx * 3 + 2] + 8.84f) * 0.32f
            drawBox(bx, max(0.25f, by), bz, 0.45f, 0.45f, 0.45f, ropeR, ropeG, ropeB, 1.1f)
        }

        GLES30.glDisableVertexAttribArray(0)
        GLES30.glDisableVertexAttribArray(1)

        // 3. Glowing Trajectories, Hawk-Eye Path, Wagon Wheel & Firework Sparks
        GLES30.glUseProgram(lineProg)
        GLES30.glUniformMatrix4fv(GLES30.glGetUniformLocation(lineProg, "uMvp"), 1, false, vp, 0)
        val uLineCol = GLES30.glGetUniformLocation(lineProg, "uColor")
        val uPtSize = GLES30.glGetUniformLocation(lineProg, "uPointSize")
        GLES30.glEnableVertexAttribArray(0)

        fun emitLines(floatCount: Int, r: Float, g: Float, b: Float, a: Float, mode: Int, ptSize: Float = 6f, width: Float = 3.5f) {
            if (floatCount < 6 && mode == GLES30.GL_LINE_STRIP) return
            lineBuf.clear()
            lineBuf.put(lineScratch, 0, floatCount)
            lineBuf.position(0)
            GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 12, lineBuf)
            GLES30.glUniform4f(uLineCol, r, g, b, a)
            GLES30.glUniform1f(uPtSize, ptSize)
            GLES30.glLineWidth(width)
            GLES30.glDrawArrays(mode, 0, floatCount / 3)
        }

        // Exact C++20 RK4 Delivery Curve (Blue pre-bounce -> Red/Gold in Hawk-Eye!)
        if (data.deliveryTrajXyz != null && data.deliveryPointCount >= 2) {
            val n = data.deliveryPointCount
            for (i in 0 until n) {
                lineScratch[i * 3 + 0] = data.deliveryTrajXyz[i * 3 + 0] * (if (data.cameraMode == Camera3DMode.HAWKEYE) 1.55f else 1.0f)
                lineScratch[i * 3 + 1] = data.deliveryTrajXyz[i * 3 + 1].coerceAtLeast(0.08f)
                lineScratch[i * 3 + 2] = data.deliveryTrajXyz[i * 3 + 2]
            }
            if (data.lastIsWicket) {
                emitLines(n * 3, 0.98f, 0.28f, 0.28f, 0.96f, GLES30.GL_LINE_STRIP, width = 6f)
            } else {
                emitLines(n * 3, 0.22f, 0.74f, 0.97f, 0.92f, GLES30.GL_LINE_STRIP, width = 5f)
            }
            // Pitch bounce glowing marker dot
            lineScratch[0] = data.bounceX * (if (data.cameraMode == Camera3DMode.HAWKEYE) 1.55f else 1.0f)
            lineScratch[1] = 0.14f
            lineScratch[2] = data.bounceZ
            emitLines(3, 0.96f, 0.77f, 0.32f, 0.98f, GLES30.GL_POINTS, ptSize = 18f)
        }

        // Post-bat 3D Shot Arc
        if (data.shotTrajXyz != null && data.shotPointCount >= 2 && ballProgress > 0.38f) {
            val n = data.shotPointCount
            for (i in 0 until n) {
                lineScratch[i * 3 + 0] = data.shotTrajXyz[i * 3 + 0] * 0.32f
                lineScratch[i * 3 + 1] = max(0.12f, data.shotTrajXyz[i * 3 + 1] * 0.55f)
                lineScratch[i * 3 + 2] = -8.84f + (data.shotTrajXyz[i * 3 + 2] + 8.84f) * 0.32f
            }
            emitLines(n * 3, ropeR, ropeG, ropeB, 0.95f, GLES30.GL_LINE_STRIP, width = 5.5f)
        }

        // Ground Wagon Wheel Lines
        var wi = 0
        for (shot in data.wagonShots.takeLast(24)) {
            if (wi + 6 >= lineScratch.size) break
            val rad = shot.angleDegrees * PI.toFloat() / 180f
            lineScratch[wi++] = 0f; lineScratch[wi++] = 0.14f; lineScratch[wi++] = -8.84f
            lineScratch[wi++] = cos(rad) * 30f * shot.distanceRatio
            lineScratch[wi++] = 0.14f
            lineScratch[wi++] = -sin(rad) * 30f * shot.distanceRatio
        }
        if (wi > 0) emitLines(wi, 0.96f, 0.77f, 0.32f, 0.36f, GLES30.GL_LINES, width = 2f)

        // 3D Firework Particle Burst on 4 / 6 / Wicket
        if ((data.lastRuns >= 4 || data.lastIsWicket) && ballProgress in 0.45f..0.98f) {
            val pPhase = (ballProgress - 0.45f) / 0.53f
            var pi = 0
            for (sp in sparks) {
                val dist = sp[1] * pPhase
                lineScratch[pi++] = cos(sp[0]) * dist
                lineScratch[pi++] = 1.2f + sp[2] * sin(pPhase * PI.toFloat())
                lineScratch[pi++] = -8.84f + sin(sp[0]) * dist
            }
            emitLines(pi, ropeR, ropeG, ropeB, (1f - pPhase).coerceIn(0f, 1f), GLES30.GL_POINTS, ptSize = 11f)
        }

        // 3D Rain streaks
        if (data.rainActive) {
            var ri = 0
            for (i in 0 until 45) {
                val rx = ((i * 3.7f) % 42f) - 21f
                val rz = ((i * 5.3f) % 42f) - 21f
                val ry = 18f - ((tSec * 22f + i * 1.7f) % 18f)
                lineScratch[ri++] = rx; lineScratch[ri++] = ry; lineScratch[ri++] = rz
                lineScratch[ri++] = rx - 0.35f; lineScratch[ri++] = ry - 1.6f; lineScratch[ri++] = rz
            }
            emitLines(ri, 0.72f, 0.90f, 1.0f, 0.45f, GLES30.GL_LINES, width = 2f)
        }

        GLES30.glDisableVertexAttribArray(0)
    }

    private fun hexToRgb(hex: Long): FloatArray = floatArrayOf(
        ((hex shr 16) and 0xFF) / 255f,
        ((hex shr 8) and 0xFF) / 255f,
        (hex and 0xFF) / 255f
    )

    private fun buildProgram(vertSrc: String, fragSrc: String): Int {
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, vertSrc)
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fragSrc)
        val prog = GLES30.glCreateProgram()
        GLES30.glAttachShader(prog, vs)
        GLES30.glAttachShader(prog, fs)
        GLES30.glLinkProgram(prog)
        return prog
    }

    private fun compileShader(type: Int, src: String): Int {
        val id = GLES30.glCreateShader(type)
        GLES30.glShaderSource(id, src)
        GLES30.glCompileShader(id)
        return id
    }

    private fun toBuffer(arr: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(arr.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
            put(arr)
            position(0)
        }

    // Unit cube with per-face normals (pos3 + norm3)
    private fun buildLitCube(): FloatArray = floatArrayOf(
        // Front (+Z)
        -0.5f,-0.5f, 0.5f, 0f,0f,1f,   0.5f,-0.5f, 0.5f, 0f,0f,1f,   0.5f, 0.5f, 0.5f, 0f,0f,1f,
        -0.5f,-0.5f, 0.5f, 0f,0f,1f,   0.5f, 0.5f, 0.5f, 0f,0f,1f,  -0.5f, 0.5f, 0.5f, 0f,0f,1f,
        // Back (-Z)
         0.5f,-0.5f,-0.5f, 0f,0f,-1f, -0.5f,-0.5f,-0.5f, 0f,0f,-1f, -0.5f, 0.5f,-0.5f, 0f,0f,-1f,
         0.5f,-0.5f,-0.5f, 0f,0f,-1f, -0.5f, 0.5f,-0.5f, 0f,0f,-1f,  0.5f, 0.5f,-0.5f, 0f,0f,-1f,
        // Left (-X)
        -0.5f,-0.5f,-0.5f,-1f,0f,0f,  -0.5f,-0.5f, 0.5f,-1f,0f,0f,  -0.5f, 0.5f, 0.5f,-1f,0f,0f,
        -0.5f,-0.5f,-0.5f,-1f,0f,0f,  -0.5f, 0.5f, 0.5f,-1f,0f,0f,  -0.5f, 0.5f,-0.5f,-1f,0f,0f,
        // Right (+X)
         0.5f,-0.5f, 0.5f, 1f,0f,0f,   0.5f,-0.5f,-0.5f, 1f,0f,0f,   0.5f, 0.5f,-0.5f, 1f,0f,0f,
         0.5f,-0.5f, 0.5f, 1f,0f,0f,   0.5f, 0.5f,-0.5f, 1f,0f,0f,   0.5f, 0.5f, 0.5f, 1f,0f,0f,
        // Top (+Y)
        -0.5f, 0.5f, 0.5f, 0f,1f,0f,   0.5f, 0.5f, 0.5f, 0f,1f,0f,   0.5f, 0.5f,-0.5f, 0f,1f,0f,
        -0.5f, 0.5f, 0.5f, 0f,1f,0f,   0.5f, 0.5f,-0.5f, 0f,1f,0f,  -0.5f, 0.5f,-0.5f, 0f,1f,0f,
        // Bottom (-Y)
        -0.5f,-0.5f,-0.5f, 0f,-1f,0f,  0.5f,-0.5f,-0.5f, 0f,-1f,0f,  0.5f,-0.5f, 0.5f, 0f,-1f,0f,
        -0.5f,-0.5f,-0.5f, 0f,-1f,0f,  0.5f,-0.5f, 0.5f, 0f,-1f,0f, -0.5f,-0.5f, 0.5f, 0f,-1f,0f
    )
}

@Composable
fun StadiumGlArena(
    sceneData: StadiumGlSceneData,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val glView = remember {
        StadiumGlSurfaceView(context).apply { updateScene(sceneData) }
    }

    DisposableEffect(glView) {
        glView.onResume()
        onDispose {
            runCatching { glView.onPause() }
        }
    }

    AndroidView(
        factory = { glView },
        update = { view -> view.updateScene(sceneData) },
        modifier = modifier
    )
}
