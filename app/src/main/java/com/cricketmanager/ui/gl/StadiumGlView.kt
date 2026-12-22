package com.cricketmanager.ui.gl

import android.annotation.SuppressLint
import android.content.Context
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.os.SystemClock
import android.util.Log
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
    BATTER("BAT"),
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
    val lastIsWide: Boolean,
    val shotAzimuthDeg: Float,
    val bounceX: Float,
    val bounceZ: Float
)

@SuppressLint("ClickableViewAccessibility")
class StadiumGlSurfaceView(context: Context) : GLSurfaceView(context) {
    private val renderer: StadiumGlRenderer
    private var lastTouchX = 0f
    private var lastTouchY = 0f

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
                lastTouchY = event.y
                parent?.requestDisallowInterceptTouchEvent(true)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.x - lastTouchX
                val dy = event.y - lastTouchY
                lastTouchX = event.x
                lastTouchY = event.y
                renderer.addOrbit(dx * 0.35f, dy * 0.16f)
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
    @Volatile private var userPitchOffset = 0f
    private var lastSeqSeen = -1L
    private var animStartMs = 0L
    private val startClockMs = SystemClock.uptimeMillis()

    // Smoothly interpolated fielder world coordinates (9 fielders)
    private val fielderX = FloatArray(9) { FieldPreset.POWERPLAY_RING.dots[it].x * 28f }
    private val fielderZ = FloatArray(9) { -FieldPreset.POWERPLAY_RING.dots[it].y * 28f }
    private val playerRig = PlayerRig3D()

    private var turfProg = 0
    private var meshProg = 0
    private var crowdProg = 0
    private var ledProg = 0
    private var lineProg = 0

    private lateinit var quadBuf: FloatBuffer
    private lateinit var cubeBuf: FloatBuffer
    private lateinit var crowdBuf: FloatBuffer
    private var crowdVertexCount = 0
    private lateinit var ledBuf: FloatBuffer
    private var ledVertexCount = 0
    private lateinit var lineBuf: FloatBuffer
    private val lineScratch = FloatArray(1024 * 3)

    private val proj = FloatArray(16)
    private val view = FloatArray(16)
    private val vp = FloatArray(16)
    private val model = FloatArray(16)

    private val sparks = Array(42) {
        floatArrayOf(
            (it * (2f * PI.toFloat() / 42f)) + Random.nextFloat() * 0.15f,
            3.5f + Random.nextFloat() * 8.0f,
            2.5f + Random.nextFloat() * 7.5f
        )
    }

    fun pushSceneData(data: StadiumGlSceneData) {
        scene = data
    }

    fun addOrbit(deltaYawDeg: Float, deltaPitch: Float) {
        userYawDeg = (userYawDeg + deltaYawDeg).coerceIn(-165f, 165f)
        userPitchOffset = (userPitchOffset + deltaPitch).coerceIn(-8f, 16f)
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glClearColor(0.024f, 0.045f, 0.09f, 1.0f)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)

        turfProg = buildProgram(StadiumShaders.TURF_VERT, StadiumShaders.TURF_FRAG, "turf")
        meshProg = buildProgram(StadiumShaders.MESH_VERT, StadiumShaders.MESH_FRAG, "mesh")
        crowdProg = buildProgram(StadiumShaders.CROWD_VERT, StadiumShaders.CROWD_FRAG, "crowd")
        ledProg = buildProgram(StadiumShaders.LED_VERT, StadiumShaders.LED_FRAG, "led")
        lineProg = buildProgram(StadiumShaders.LINE_VERT, StadiumShaders.LINE_FRAG, "line")

        val R = 42f
        quadBuf = toBuffer(
            floatArrayOf(
                -R, 0f, -R,   R, 0f, -R,   R, 0f,  R,
                -R, 0f, -R,   R, 0f,  R,  -R, 0f,  R
            )
        )
        cubeBuf = toBuffer(buildLitCube())

        // 48-segment curved multi-tier Crowd Bowl (lower -> upper sloped ring)
        val crowdArr = buildRingMesh(segments = 48, rBot = 36.2f, rTop = 43.5f, yBot = 1.6f, yTop = 10.6f)
        crowdVertexCount = crowdArr.size / 5
        crowdBuf = toBuffer(crowdArr)

        // 48-segment animated 360-degree LED Perimeter Board ring
        val ledArr = buildRingMesh(segments = 48, rBot = 34.4f, rTop = 34.55f, yBot = 0.05f, yTop = 1.50f)
        ledVertexCount = ledArr.size / 5
        ledBuf = toBuffer(ledArr)

        lineBuf = ByteBuffer.allocateDirect(lineScratch.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        val h = max(1, height)
        GLES30.glViewport(0, 0, width, h)
        Matrix.perspectiveM(proj, 0, 48f, width.toFloat() / h.toFloat(), 0.5f, 190f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val data = scene ?: return
        val nowMs = SystemClock.uptimeMillis()
        val tSec = (nowMs - startClockMs) / 1000f

        if (data.animationSeq != lastSeqSeen) {
            lastSeqSeen = data.animationSeq
            animStartMs = nowMs
        }
        val animElapsed = ((nowMs - animStartMs) / 1000f).coerceIn(0f, 3.2f)
        val ballProgress = (animElapsed / 1.45f).coerceIn(0f, 1f)

        val fogR: Float
        val fogG: Float
        val fogB: Float
        when (data.weather) {
            WeatherCondition.OVERCAST -> { fogR = 0.06f; fogG = 0.08f; fogB = 0.13f }
            WeatherCondition.HUMID_DEW -> { fogR = 0.03f; fogG = 0.08f; fogB = 0.12f }
            WeatherCondition.SUNNY -> { fogR = 0.024f; fogG = 0.045f; fogB = 0.09f }
        }
        GLES30.glClearColor(fogR, fogG, fogB, 1.0f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        // Move 9 articulated fielders smoothly + detect sprinting for stride animation
        val fielderMoving = BooleanArray(9)
        data.fieldPreset.dots.forEachIndexed { idx, dot ->
            if (idx < 9) {
                val tx = dot.x * 29f
                val tz = -dot.y * 29f
                val dx = tx - fielderX[idx]
                val dz = tz - fielderZ[idx]
                fielderMoving[idx] = (dx * dx + dz * dz) > 0.12f
                fielderX[idx] += dx * 0.10f
                fielderZ[idx] += dz * 0.10f
            }
        }

        // Camera selection: Broadcast Orbit / Behind-the-Batter POV / Bowler's End / Hawk-Eye
        val camYawRad = (userYawDeg * PI / 180.0).toFloat()
        val camX: Float
        val camY: Float
        val camZ: Float
        val lookX: Float
        val lookY: Float
        val lookZ: Float

        when (data.cameraMode) {
            Camera3DMode.HAWKEYE -> {
                val dolly = sin(tSec * 0.55f) * 2.0f
                camX = sin(camYawRad) * 9.5f + dolly * 0.4f
                camY = (4.8f + userPitchOffset * 0.25f).coerceIn(2.0f, 12f)
                camZ = 14.8f * cos(camYawRad) - 2.0f
                lookX = 0f; lookY = 0.55f; lookZ = -6.5f
            }
            Camera3DMode.BATTER -> {
                // Dramatic behind-the-batter POV looking straight down 22 yards at the bowler!
                camX = sin(camYawRad) * 3.8f + 0.3f
                camY = (2.8f + userPitchOffset * 0.18f).coerceIn(1.8f, 8f)
                camZ = -14.8f * cos(camYawRad)
                lookX = 0f; lookY = 1.0f; lookZ = 8.5f
            }
            Camera3DMode.BOWLER -> {
                camX = sin(camYawRad) * 14f
                camY = (7.2f + userPitchOffset * 0.35f).coerceIn(3.0f, 18f)
                camZ = 22.8f * cos(camYawRad)
                lookX = 0f; lookY = 0.7f; lookZ = -6.5f
            }
            Camera3DMode.BROADCAST -> {
                val gentle = sin(tSec * 0.24f) * 8f * (PI.toFloat() / 180f)
                val ang = camYawRad + gentle
                camX = sin(ang) * 32.5f
                camY = (21.0f + userPitchOffset).coerceIn(10f, 36f)
                camZ = cos(ang) * 38.5f
                lookX = 0f; lookY = 0.6f; lookZ = -2.2f
            }
        }

        Matrix.setLookAtM(view, 0, camX, camY, camZ, lookX, lookY, lookZ, 0f, 1f, 0f)
        Matrix.multiplyMM(vp, 0, proj, 0, view, 0)

        // Dynamic event excitement & LED color surge on 4 / 6 / Wicket
        val isBigEvent = (data.lastRuns >= 4 || data.lastIsWicket) && ballProgress > 0.44f
        val excitement = if (isBigEvent) (1f - ((ballProgress - 0.44f) / 0.56f)).coerceIn(0f, 1f) else 0f
        val ropeR: Float; val ropeG: Float; val ropeB: Float
        if (ballProgress > 0.44f && data.lastRuns == 6) {
            ropeR = 0.96f; ropeG = 0.77f; ropeB = 0.32f
        } else if (ballProgress > 0.44f && data.lastRuns == 4) {
            ropeR = 0.13f; ropeG = 0.85f; ropeB = 0.48f
        } else if (ballProgress > 0.44f && data.lastIsWicket) {
            ropeR = 0.94f; ropeG = 0.26f; ropeB = 0.26f
        } else {
            ropeR = 0.88f; ropeG = 0.94f; ropeB = 0.96f
        }

        val homeCol = hexToRgb(data.battingKit.primaryHex)
        val homeTrim = hexToRgb(data.battingKit.trimHex)
        val bowlCol = hexToRgb(data.bowlingKit.primaryHex)
        val bowlTrim = hexToRgb(data.bowlingKit.trimHex)

        // 1. Procedural GLSL Turf & Pitch with Bounce Scuff Ring
        GLES30.glUseProgram(turfProg)
        GLES30.glUniformMatrix4fv(GLES30.glGetUniformLocation(turfProg, "uMvp"), 1, false, vp, 0)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(turfProg, "uTime"), tSec)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(turfProg, "uRadius"), 33.5f)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(turfProg, "uRain"), if (data.rainActive) 1f else 0f)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(turfProg, "uPitchWear"), data.pitchWear.toFloat())
        GLES30.glUniform3f(GLES30.glGetUniformLocation(turfProg, "uRopeColor"), ropeR, ropeG, ropeB)
        GLES30.glUniform3f(GLES30.glGetUniformLocation(turfProg, "uCamPos"), camX, camY, camZ)
        GLES30.glUniform2f(GLES30.glGetUniformLocation(turfProg, "uBouncePos"), data.bounceX, data.bounceZ)
        GLES30.glUniform3f(GLES30.glGetUniformLocation(turfProg, "uFogColor"), fogR, fogG, fogB)
        quadBuf.position(0)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 12, quadBuf)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 6)
        GLES30.glDisableVertexAttribArray(0)

        // 2. Animated 360° LED Perimeter Advertising Boards
        GLES30.glUseProgram(ledProg)
        GLES30.glUniformMatrix4fv(GLES30.glGetUniformLocation(ledProg, "uMvp"), 1, false, vp, 0)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(ledProg, "uTime"), tSec)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(ledProg, "uExcitement"), excitement)
        GLES30.glUniform3f(GLES30.glGetUniformLocation(ledProg, "uTeamA"), homeCol[0], homeCol[1], homeCol[2])
        GLES30.glUniform3f(GLES30.glGetUniformLocation(ledProg, "uEventColor"), ropeR, ropeG, ropeB)
        bindPosUvAndDraw(ledBuf, ledVertexCount)

        // 3. Multi-Tier Curved Crowd Bowl with Mexican Wave + Phone Flashes!
        GLES30.glUseProgram(crowdProg)
        GLES30.glUniformMatrix4fv(GLES30.glGetUniformLocation(crowdProg, "uMvp"), 1, false, vp, 0)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(crowdProg, "uTime"), tSec)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(crowdProg, "uExcitement"), excitement)
        GLES30.glUniform3f(GLES30.glGetUniformLocation(crowdProg, "uTeamA"), homeCol[0], homeCol[1], homeCol[2])
        GLES30.glUniform3f(GLES30.glGetUniformLocation(crowdProg, "uTeamB"), bowlCol[0], bowlCol[1], bowlCol[2])
        GLES30.glUniform3f(GLES30.glGetUniformLocation(crowdProg, "uEventColor"), ropeR, ropeG, ropeB)
        bindPosUvAndDraw(crowdBuf, crowdVertexCount)

        // 4. Lit 3D Mesh Objects + Hierarchical Articulated 3D Players!
        GLES30.glUseProgram(meshProg)
        val uMvp = GLES30.glGetUniformLocation(meshProg, "uMvp")
        val uModel = GLES30.glGetUniformLocation(meshProg, "uModel")
        val uCol = GLES30.glGetUniformLocation(meshProg, "uColor")
        val uCam = GLES30.glGetUniformLocation(meshProg, "uCamPos")
        val uFog = GLES30.glGetUniformLocation(meshProg, "uFogColor")
        val uEmi = GLES30.glGetUniformLocation(meshProg, "uEmissive")
        GLES30.glUniform3f(uCam, camX, camY, camZ)
        GLES30.glUniform3f(uFog, fogR, fogG, fogB)
        GLES30.glUniformMatrix4fv(uMvp, 1, false, vp, 0)

        cubeBuf.position(0)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 24, cubeBuf)
        cubeBuf.position(3)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, 24, cubeBuf)

        playerRig.bindUniforms(uModel, uCol, uEmi)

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

        // Sightscreens behind bowler & batter ends
        drawBox(0f, 2.2f, 34.0f, 9.2f, 4.4f, 0.4f, 0.94f, 0.95f, 0.96f, 0.14f)
        drawBox(0f, 2.2f, -34.0f, 9.2f, 4.4f, 0.4f, 0.94f, 0.95f, 0.96f, 0.14f)

        // Elevated Broadcast Scoreboard Screen on the North-East rim
        drawBox(18f, 13.0f, -36.5f, 11.5f, 4.8f, 0.8f, 0.08f, 0.11f, 0.18f, 0.25f)
        drawBox(18f, 13.0f, -36.0f, 10.6f, 3.8f, 0.2f, ropeR, ropeG, ropeB, 0.48f + excitement * 0.4f)

        // 4 Tall Floodlight Lattice Towers
        val towers = arrayOf(
            floatArrayOf(-35f, -35f), floatArrayOf(35f, -35f),
            floatArrayOf(-35f, 35f), floatArrayOf(35f, 35f)
        )
        for (tw in towers) {
            drawBox(tw[0], 11f, tw[1], 1.15f, 22f, 1.15f, 0.34f, 0.41f, 0.52f)
            drawBox(tw[0], 22.4f, tw[1], 4.8f, 2.2f, 1.6f, 0.98f, 0.99f, 1.0f, 1.35f)
        }

        // 3D Stumps & Tumbling LED Bails
        val wktHit = data.lastIsWicket && ballProgress > 0.45f
        val shatterT = if (wktHit) ((ballProgress - 0.45f) * 2.1f).coerceIn(0f, 1f) else 0f
        for (s in -1..1) {
            val ox = s * 0.11f
            drawBox(ox, 0.42f, 10.06f, 0.055f, 0.84f, 0.055f, 0.95f, 0.82f, 0.42f)
            val tilt = if (wktHit) s * 50f * shatterT else 0f
            val sr = if (wktHit) 0.98f else 0.96f
            val sg = if (wktHit) 0.25f else 0.84f
            val sb = if (wktHit) 0.25f else 0.45f
            drawBox(ox + shatterT * s * 0.18f, 0.42f - shatterT * 0.08f, -10.06f - shatterT * 0.4f, 0.065f, 0.85f, 0.065f, sr, sg, sb, if (wktHit) 0.9f else 0.1f, rotZ = tilt)
        }
        if (wktHit) {
            drawBox(-0.2f - shatterT * 0.85f, 0.9f + sin(shatterT * PI.toFloat()) * 1.55f, -10.3f - shatterT * 1.6f, 0.18f, 0.05f, 0.05f, 1f, 0.2f, 0.2f, 1.5f, rotZ = shatterT * 260f)
            drawBox(0.2f + shatterT * 0.95f, 0.9f + sin(shatterT * PI.toFloat()) * 1.25f, -10.4f - shatterT * 1.3f, 0.18f, 0.05f, 0.05f, 1f, 0.82f, 0.2f, 1.5f, rotZ = -shatterT * 220f)
        } else {
            drawBox(0f, 0.86f, -10.06f, 0.28f, 0.045f, 0.045f, 0.98f, 0.90f, 0.55f, 0.28f)
        }

        // Articulated 3D Players: Striker, Non-Striker, Bowler, Wicket-Keeper, Umpire, 9 Fielders!
        playerRig.drawBatter(
            x = 0.28f, z = -8.84f,
            jersey = homeCol, trim = homeTrim,
            ballProgress = ballProgress, tSec = tSec,
            shotAzimuthDeg = data.shotAzimuthDeg, runsOnBall = data.lastRuns, isStriker = true
        )
        playerRig.drawBatter(
            x = -1.15f, z = 8.40f,
            jersey = homeCol, trim = homeTrim,
            ballProgress = ballProgress, tSec = tSec + 0.5f,
            shotAzimuthDeg = 270f, runsOnBall = 0, isStriker = false
        )
        playerRig.drawBowler(
            x = 0.35f, z = 10.6f,
            jersey = bowlCol, trim = bowlTrim,
            ballProgress = ballProgress, tSec = tSec
        )
        playerRig.drawWicketKeeper(
            x = 0.0f, z = -12.1f,
            jersey = bowlCol, trim = bowlTrim,
            ballProgress = ballProgress, tSec = tSec
        )
        playerRig.drawUmpire(
            x = -0.25f, z = 12.2f,
            isWicketOut = data.lastIsWicket && ballProgress > 0.52f,
            isSixSignal = data.lastRuns == 6 && ballProgress > 0.52f,
            isWideSignal = data.lastIsWide && ballProgress > 0.45f
        )
        for (i in 0 until 9) {
            playerRig.drawFielder(
                x = fielderX[i], z = fielderZ[i],
                jersey = bowlCol, trim = bowlTrim,
                isMoving = fielderMoving[i],
                tSec = tSec, phaseOffset = i * 0.7f
            )
        }

        // Animated 3D Cricket Ball riding the exact C++20 RK4 curve!
        if (data.deliveryTrajXyz != null && data.deliveryPointCount >= 2 && ballProgress <= 0.48f) {
            val u = (ballProgress / 0.48f).coerceIn(0f, 1f)
            val idx = ((data.deliveryPointCount - 1) * u).toInt().coerceIn(0, data.deliveryPointCount - 1)
            val bx = data.deliveryTrajXyz[idx * 3 + 0]
            val by = data.deliveryTrajXyz[idx * 3 + 1]
            val bz = data.deliveryTrajXyz[idx * 3 + 2]
            drawBox(bx, max(0.20f, by), bz, 0.30f, 0.30f, 0.30f, 0.99f, 0.99f, 1.0f, 1.0f)
        } else if (data.shotTrajXyz != null && data.shotPointCount >= 2 && ballProgress in 0.48f..0.99f) {
            val u = ((ballProgress - 0.48f) / 0.52f).coerceIn(0f, 1f)
            val idx = ((data.shotPointCount - 1) * u).toInt().coerceIn(0, data.shotPointCount - 1)
            val bx = data.shotTrajXyz[idx * 3 + 0] * 0.32f
            val by = data.shotTrajXyz[idx * 3 + 1] * 0.55f
            val bz = -8.84f + (data.shotTrajXyz[idx * 3 + 2] + 8.84f) * 0.32f
            drawBox(bx, max(0.22f, by), bz, 0.38f, 0.38f, 0.38f, ropeR, ropeG, ropeB, 1.2f)
        }

        GLES30.glDisableVertexAttribArray(0)
        GLES30.glDisableVertexAttribArray(1)

        // 5. Glowing Trajectories, Hawk-Eye Path, Wagon Wheel, Fireworks & Rain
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

        if (data.deliveryTrajXyz != null && data.deliveryPointCount >= 2) {
            val n = data.deliveryPointCount
            val xScale = if (data.cameraMode == Camera3DMode.HAWKEYE) 1.55f else 1.0f
            for (i in 0 until n) {
                lineScratch[i * 3 + 0] = data.deliveryTrajXyz[i * 3 + 0] * xScale
                lineScratch[i * 3 + 1] = data.deliveryTrajXyz[i * 3 + 1].coerceAtLeast(0.08f)
                lineScratch[i * 3 + 2] = data.deliveryTrajXyz[i * 3 + 2]
            }
            if (data.lastIsWicket) emitLines(n * 3, 0.98f, 0.28f, 0.28f, 0.96f, GLES30.GL_LINE_STRIP, width = 6f)
            else emitLines(n * 3, 0.22f, 0.74f, 0.97f, 0.92f, GLES30.GL_LINE_STRIP, width = 5f)
            lineScratch[0] = data.bounceX * xScale
            lineScratch[1] = 0.14f
            lineScratch[2] = data.bounceZ
            emitLines(3, 0.96f, 0.77f, 0.32f, 0.98f, GLES30.GL_POINTS, ptSize = 18f)
        }

        if (data.shotTrajXyz != null && data.shotPointCount >= 2 && ballProgress > 0.38f) {
            val n = data.shotPointCount
            for (i in 0 until n) {
                lineScratch[i * 3 + 0] = data.shotTrajXyz[i * 3 + 0] * 0.32f
                lineScratch[i * 3 + 1] = max(0.12f, data.shotTrajXyz[i * 3 + 1] * 0.55f)
                lineScratch[i * 3 + 2] = -8.84f + (data.shotTrajXyz[i * 3 + 2] + 8.84f) * 0.32f
            }
            emitLines(n * 3, ropeR, ropeG, ropeB, 0.95f, GLES30.GL_LINE_STRIP, width = 5.5f)
        }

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

        if ((data.lastRuns >= 4 || data.lastIsWicket) && ballProgress in 0.45f..0.98f) {
            val pPhase = (ballProgress - 0.45f) / 0.53f
            var pi = 0
            for (sp in sparks) {
                val dist = sp[1] * pPhase
                lineScratch[pi++] = cos(sp[0]) * dist
                lineScratch[pi++] = 1.4f + sp[2] * sin(pPhase * PI.toFloat())
                lineScratch[pi++] = -8.84f + sin(sp[0]) * dist
            }
            emitLines(pi, ropeR, ropeG, ropeB, (1f - pPhase).coerceIn(0f, 1f), GLES30.GL_POINTS, ptSize = 12f)
        }

        if (data.rainActive) {
            var ri = 0
            for (i in 0 until 48) {
                val rx = ((i * 3.7f) % 44f) - 22f
                val rz = ((i * 5.3f) % 44f) - 22f
                val ry = 19f - ((tSec * 22f + i * 1.7f) % 19f)
                lineScratch[ri++] = rx; lineScratch[ri++] = ry; lineScratch[ri++] = rz
                lineScratch[ri++] = rx - 0.35f; lineScratch[ri++] = ry - 1.6f; lineScratch[ri++] = rz
            }
            emitLines(ri, 0.72f, 0.90f, 1.0f, 0.45f, GLES30.GL_LINES, width = 2f)
        }

        GLES30.glDisableVertexAttribArray(0)
    }

    private fun bindPosUvAndDraw(buf: FloatBuffer, vertexCount: Int) {
        buf.position(0)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 20, buf)
        buf.position(3)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, 20, buf)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, vertexCount)
        GLES30.glDisableVertexAttribArray(0)
        GLES30.glDisableVertexAttribArray(1)
    }

    // Builds a sloped cylindrical stadium ring mesh with (x,y,z, u,v) vertices
    private fun buildRingMesh(segments: Int, rBot: Float, rTop: Float, yBot: Float, yTop: Float): FloatArray {
        val out = FloatArray(segments * 6 * 5)
        var k = 0
        for (i in 0 until segments) {
            val u0 = i.toFloat() / segments
            val u1 = (i + 1).toFloat() / segments
            val a0 = u0 * 2f * PI.toFloat()
            val a1 = u1 * 2f * PI.toFloat()
            val c0 = cos(a0); val s0 = sin(a0)
            val c1 = cos(a1); val s1 = sin(a1)

            fun push(x: Float, y: Float, z: Float, u: Float, v: Float) {
                out[k++] = x; out[k++] = y; out[k++] = z; out[k++] = u; out[k++] = v
            }
            push(c0 * rBot, yBot, s0 * rBot, u0, 0f)
            push(c1 * rBot, yBot, s1 * rBot, u1, 0f)
            push(c1 * rTop, yTop, s1 * rTop, u1, 1f)

            push(c0 * rBot, yBot, s0 * rBot, u0, 0f)
            push(c1 * rTop, yTop, s1 * rTop, u1, 1f)
            push(c0 * rTop, yTop, s0 * rTop, u0, 1f)
        }
        return out
    }

    private fun hexToRgb(hex: Long): FloatArray = floatArrayOf(
        ((hex shr 16) and 0xFF) / 255f,
        ((hex shr 8) and 0xFF) / 255f,
        (hex and 0xFF) / 255f
    )

    private fun buildProgram(vertSrc: String, fragSrc: String, tag: String): Int {
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, vertSrc, "$tag.vert")
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fragSrc, "$tag.frag")
        val prog = GLES30.glCreateProgram()
        GLES30.glAttachShader(prog, vs)
        GLES30.glAttachShader(prog, fs)
        GLES30.glLinkProgram(prog)
        val status = IntArray(1)
        GLES30.glGetProgramiv(prog, GLES30.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            Log.e("StadiumGl", "Link failed [$tag]: ${GLES30.glGetProgramInfoLog(prog)}")
        }
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
        return prog
    }

    private fun compileShader(type: Int, src: String, tag: String): Int {
        val id = GLES30.glCreateShader(type)
        GLES30.glShaderSource(id, src)
        GLES30.glCompileShader(id)
        val status = IntArray(1)
        GLES30.glGetShaderiv(id, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            Log.e("StadiumGl", "Compile failed [$tag]: ${GLES30.glGetShaderInfoLog(id)}")
        }
        return id
    }

    private fun toBuffer(arr: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(arr.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
            put(arr)
            position(0)
        }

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
