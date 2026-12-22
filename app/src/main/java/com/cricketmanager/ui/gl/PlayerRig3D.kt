package com.cricketmanager.ui.gl

import android.opengl.GLES30
import android.opengl.Matrix
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Zero-allocation hierarchical 3D articulated humanoid skeleton renderer (OpenGL ES 3.0).
 * Uses a pre-allocated matrix stack so 13 articulated players (striker, non-striker, bowler,
 * wicket-keeper, umpire, and 9 fielders) animate smoothly at 90/120 Hz with zero GC pressure.
 */
class PlayerRig3D {
    private val stack = Array(8) { FloatArray(16) }
    private val scratch = FloatArray(16)
    private var top = 0

    private var uModelLoc = -1
    private var uColorLoc = -1
    private var uEmissiveLoc = -1

    private val skin = floatArrayOf(0.86f, 0.68f, 0.52f)
    private val whitePad = floatArrayOf(0.94f, 0.96f, 0.98f)
    private val darkBoot = floatArrayOf(0.14f, 0.16f, 0.22f)
    private val willow = floatArrayOf(0.92f, 0.78f, 0.55f)
    private val batGrip = floatArrayOf(0.15f, 0.18f, 0.26f)
    private val gloveWhite = floatArrayOf(0.96f, 0.96f, 0.98f)
    private val visor = floatArrayOf(0.18f, 0.22f, 0.28f)
    private val umpireShirt = floatArrayOf(0.96f, 0.97f, 0.98f)
    private val umpirePants = floatArrayOf(0.10f, 0.12f, 0.18f)

    fun bindUniforms(modelLoc: Int, colorLoc: Int, emissiveLoc: Int) {
        uModelLoc = modelLoc
        uColorLoc = colorLoc
        uEmissiveLoc = emissiveLoc
    }

    private fun push() {
        if (top + 1 < stack.size) {
            System.arraycopy(stack[top], 0, stack[top + 1], 0, 16)
            top++
        }
    }

    private fun pop() {
        if (top > 0) top--
    }

    private fun resetRoot(x: Float, y: Float, z: Float, yawDeg: Float, scale: Float = 1f) {
        top = 0
        Matrix.setIdentityM(stack[0], 0)
        Matrix.translateM(stack[0], 0, x, y, z)
        Matrix.rotateM(stack[0], 0, yawDeg, 0f, 1f, 0f)
        if (scale != 1f) Matrix.scaleM(stack[0], 0, scale, scale, scale)
    }

    private fun drawPart(
        ox: Float, oy: Float, oz: Float,
        sx: Float, sy: Float, sz: Float,
        rgb: FloatArray,
        emissive: Float = 0.04f
    ) {
        System.arraycopy(stack[top], 0, scratch, 0, 16)
        Matrix.translateM(scratch, 0, ox, oy, oz)
        Matrix.scaleM(scratch, 0, sx, sy, sz)
        GLES30.glUniformMatrix4fv(uModelLoc, 1, false, scratch, 0)
        GLES30.glUniform3f(uColorLoc, rgb[0], rgb[1], rgb[2])
        GLES30.glUniform1f(uEmissiveLoc, emissive)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 36)
    }

    private fun drawHumanoid(
        jersey: FloatArray,
        trim: FloatArray,
        pants: FloatArray,
        helmetOrCap: FloatArray,
        hasHelmet: Boolean,
        hasPads: Boolean,
        hasBatInRightHand: Boolean,
        torsoLeanX: Float,
        torsoTwistY: Float,
        leftArmX: Float,
        rightArmX: Float,
        leftArmZ: Float = 0f,
        rightArmZ: Float,
        leftForeX: Float,
        rightForeX: Float,
        leftLegX: Float,
        rightLegX: Float,
        leftKneeX: Float,
        rightKneeX: Float,
        batTiltX: Float = 0f,
        batSwingZ: Float = 0f
    ) {
        // Pelvis root sits around y = 0.96m above ground
        drawPart(0f, 0f, 0f, 0.36f, 0.16f, 0.22f, pants)

        // Left Leg -> Knee -> Shin/Pad -> Boot
        push()
        Matrix.translateM(stack[top], 0, -0.10f, -0.06f, 0f)
        Matrix.rotateM(stack[top], 0, leftLegX, 1f, 0f, 0f)
        drawPart(0f, -0.22f, 0f, 0.14f, 0.44f, 0.15f, pants)
        Matrix.translateM(stack[top], 0, 0f, -0.44f, 0f)
        Matrix.rotateM(stack[top], 0, leftKneeX, 1f, 0f, 0f)
        drawPart(0f, -0.21f, 0f, if (hasPads) 0.17f else 0.12f, 0.42f, if (hasPads) 0.18f else 0.13f, if (hasPads) whitePad else pants)
        drawPart(0f, -0.44f, 0.05f, 0.13f, 0.10f, 0.24f, darkBoot)
        pop()

        // Right Leg -> Knee -> Shin/Pad -> Boot
        push()
        Matrix.translateM(stack[top], 0, 0.10f, -0.06f, 0f)
        Matrix.rotateM(stack[top], 0, rightLegX, 1f, 0f, 0f)
        drawPart(0f, -0.22f, 0f, 0.14f, 0.44f, 0.15f, pants)
        Matrix.translateM(stack[top], 0, 0f, -0.44f, 0f)
        Matrix.rotateM(stack[top], 0, rightKneeX, 1f, 0f, 0f)
        drawPart(0f, -0.21f, 0f, if (hasPads) 0.17f else 0.12f, 0.42f, if (hasPads) 0.18f else 0.13f, if (hasPads) whitePad else pants)
        drawPart(0f, -0.44f, 0.05f, 0.13f, 0.10f, 0.24f, darkBoot)
        pop()

        // Spine / Torso (lean + shoulder twist)
        push()
        Matrix.translateM(stack[top], 0, 0f, 0.08f, 0f)
        Matrix.rotateM(stack[top], 0, torsoTwistY, 0f, 1f, 0f)
        Matrix.rotateM(stack[top], 0, torsoLeanX, 1f, 0f, 0f)
        // Main jersey chest + shoulder accent band
        drawPart(0f, 0.28f, 0f, 0.42f, 0.56f, 0.24f, jersey, 0.10f)
        drawPart(0f, 0.49f, 0f, 0.44f, 0.10f, 0.26f, trim, 0.16f)

        // Neck & Head + Helmet/Cap
        push()
        Matrix.translateM(stack[top], 0, 0f, 0.60f, 0f)
        drawPart(0f, 0.05f, 0f, 0.13f, 0.10f, 0.13f, skin)
        drawPart(0f, 0.20f, 0f, 0.26f, 0.27f, 0.26f, skin)
        if (hasHelmet) {
            drawPart(0f, 0.26f, -0.01f, 0.30f, 0.20f, 0.30f, helmetOrCap, 0.12f)
            drawPart(0f, 0.15f, 0.16f, 0.24f, 0.06f, 0.06f, visor) // Helmet grille
        } else {
            drawPart(0f, 0.31f, 0f, 0.27f, 0.10f, 0.28f, helmetOrCap, 0.10f)
            drawPart(0f, 0.29f, 0.16f, 0.23f, 0.04f, 0.14f, helmetOrCap, 0.08f) // Cap brim
        }
        pop()

        // Left Arm -> Forearm -> Hand
        push()
        Matrix.translateM(stack[top], 0, -0.27f, 0.48f, 0f)
        Matrix.rotateM(stack[top], 0, leftArmZ, 0f, 0f, 1f)
        Matrix.rotateM(stack[top], 0, leftArmX, 1f, 0f, 0f)
        drawPart(0f, -0.15f, 0f, 0.12f, 0.30f, 0.12f, jersey)
        Matrix.translateM(stack[top], 0, 0f, -0.30f, 0f)
        Matrix.rotateM(stack[top], 0, leftForeX, 1f, 0f, 0f)
        drawPart(0f, -0.14f, 0f, 0.10f, 0.28f, 0.10f, skin)
        drawPart(0f, -0.29f, 0f, 0.11f, 0.11f, 0.11f, if (hasPads) gloveWhite else skin)
        pop()

        // Right Arm -> Forearm -> Hand -> Optional 3D Cricket Bat!
        push()
        Matrix.translateM(stack[top], 0, 0.27f, 0.48f, 0f)
        Matrix.rotateM(stack[top], 0, rightArmZ, 0f, 0f, 1f)
        Matrix.rotateM(stack[top], 0, rightArmX, 1f, 0f, 0f)
        drawPart(0f, -0.15f, 0f, 0.12f, 0.30f, 0.12f, jersey)
        Matrix.translateM(stack[top], 0, 0f, -0.30f, 0f)
        Matrix.rotateM(stack[top], 0, rightForeX, 1f, 0f, 0f)
        drawPart(0f, -0.14f, 0f, 0.10f, 0.28f, 0.10f, skin)
        drawPart(0f, -0.29f, 0f, 0.11f, 0.11f, 0.11f, if (hasPads) gloveWhite else skin)

        if (hasBatInRightHand) {
            push()
            Matrix.translateM(stack[top], 0, 0f, -0.30f, 0.04f)
            Matrix.rotateM(stack[top], 0, batSwingZ, 0f, 0f, 1f)
            Matrix.rotateM(stack[top], 0, batTiltX, 1f, 0f, 0f)
            drawPart(0f, -0.15f, 0f, 0.045f, 0.30f, 0.045f, batGrip)
            drawPart(0f, -0.58f, 0f, 0.15f, 0.62f, 0.055f, willow, 0.06f)
            drawPart(0f, -0.50f, 0.03f, 0.11f, 0.20f, 0.015f, trim, 0.15f)
            pop()
        }
        pop()

        pop() // end torso
    }

    fun drawBatter(
        x: Float, z: Float,
        jersey: FloatArray, trim: FloatArray,
        ballProgress: Float,
        tSec: Float,
        shotAzimuthDeg: Float,
        runsOnBall: Int,
        isStriker: Boolean
    ) {
        val idle = sin(tSec * 2.8f) * 3f
        val swingPhase = when {
            !isStriker -> 0f
            ballProgress < 0.28f -> 0f
            ballProgress < 0.42f -> (ballProgress - 0.28f) / 0.14f // backlift
            ballProgress < 0.56f -> 1f + (ballProgress - 0.42f) / 0.14f // downswing -> impact -> loft
            ballProgress < 0.85f -> 2f + (ballProgress - 0.56f) / 0.29f // follow-through
            else -> 0f
        }

        // Pull/cut/drive yaw twist based on real shot azimuth
        val dirTwist = ((shotAzimuthDeg - 270f) * 0.42f).coerceIn(-36f, 36f)
        val isLofted = runsOnBall >= 4
        val torsoTwist = when {
            swingPhase in 1f..2f -> (swingPhase - 1f) * dirTwist
            swingPhase in 2f..3f -> dirTwist * (1f - (swingPhase - 2f) * 0.4f)
            else -> 40f // classic side-on batting stance
        }
        val rightArmX = when {
            swingPhase in 0.01f..1f -> 18f + swingPhase * 52f // backlift behind hip
            swingPhase in 1f..2f -> 70f - (swingPhase - 1f) * (if (isLofted) 185f else 145f) // whip forward & up!
            swingPhase in 2f..3f -> (if (isLofted) -115f else -75f) + (swingPhase - 2f) * 55f // follow-through settle
            else -> -14f + idle
        }
        val leftArmX = rightArmX * 0.72f
        val batTiltX = when {
            swingPhase in 0.01f..1f -> 28f + swingPhase * 22f
            swingPhase in 1f..2f -> 50f - (swingPhase - 1f) * (if (isLofted) 110f else 75f)
            else -> 18f
        }
        val frontStep = if (isStriker && ballProgress in 0.34f..0.75f) -26f else -10f
        val crouch = if (isStriker) 0.90f else 0.94f

        resetRoot(x, crouch, z, yawDeg = 0f, scale = 1.08f)
        drawHumanoid(
            jersey = jersey, trim = trim, pants = jersey, helmetOrCap = jersey,
            hasHelmet = true, hasPads = true, hasBatInRightHand = true,
            torsoLeanX = 16f, torsoTwistY = torsoTwist,
            leftArmX = leftArmX, rightArmX = rightArmX, rightArmZ = -10f,
            leftForeX = -32f, rightForeX = -28f,
            leftLegX = frontStep, rightLegX = 10f,
            leftKneeX = 24f, rightKneeX = 18f,
            batTiltX = batTiltX, batSwingZ = if (runsOnBall == 6) -16f else -8f
        )
    }

    fun drawBowler(
        x: Float, z: Float,
        jersey: FloatArray, trim: FloatArray,
        ballProgress: Float,
        tSec: Float
    ) {
        val inRunUp = ballProgress < 0.24f
        val inAction = ballProgress in 0.24f..0.52f
        val runCycle = sin(tSec * 15f)
        val stride = if (inRunUp) runCycle * 42f else if (inAction) -28f else sin(tSec * 2f) * 4f

        // 360-degree overhead bowling wheel-arm release!
        val bowlingArmX = when {
            inRunUp -> -runCycle * 32f - 18f
            inAction -> {
                val u = (ballProgress - 0.24f) / 0.28f
                90f + u * 270f // Back (+90) -> UP (+180 release) -> Forward (+270) -> Down (+360)
            }
            else -> 12f
        }
        val gatherZ = if (inAction) -22f else 0f
        val lean = if (inRunUp) 22f else if (inAction) 28f else 8f
        val runUpZOffset = if (inRunUp) (1f - ballProgress / 0.24f) * 5.2f else 0f

        resetRoot(x, 0.96f, z + runUpZOffset, yawDeg = 180f, scale = 1.06f)
        drawHumanoid(
            jersey = jersey, trim = trim, pants = jersey, helmetOrCap = trim,
            hasHelmet = false, hasPads = false, hasBatInRightHand = false,
            torsoLeanX = lean, torsoTwistY = if (inAction) 30f else 0f,
            leftArmX = if (inAction) -55f else -stride * 0.7f,
            rightArmX = bowlingArmX, rightArmZ = gatherZ,
            leftForeX = -25f, rightForeX = if (inAction) -6f else -20f,
            leftLegX = stride, rightLegX = -stride,
            leftKneeX = if (inRunUp) 34f else 12f, rightKneeX = if (inRunUp) 24f else 12f
        )
    }

    fun drawWicketKeeper(
        x: Float, z: Float,
        jersey: FloatArray, trim: FloatArray,
        ballProgress: Float,
        tSec: Float
    ) {
        val standUp = ballProgress > 0.56f
        val hipY = if (standUp) 0.90f else 0.72f
        val legBend = if (standUp) -12f else -52f
        val kneeBend = if (standUp) 18f else 78f

        resetRoot(x, hipY, z, yawDeg = 0f, scale = 1.02f)
        drawHumanoid(
            jersey = jersey, trim = trim, pants = jersey, helmetOrCap = jersey,
            hasHelmet = true, hasPads = true, hasBatInRightHand = false,
            torsoLeanX = if (standUp) 12f else 36f, torsoTwistY = 0f,
            leftArmX = -46f + sin(tSec * 3f) * 4f,
            rightArmX = -46f + sin(tSec * 3f) * 4f, rightArmZ = 0f,
            leftForeX = -32f, rightForeX = -32f,
            leftLegX = legBend, rightLegX = legBend,
            leftKneeX = kneeBend, rightKneeX = kneeBend
        )
    }

    fun drawFielder(
        x: Float, z: Float,
        jersey: FloatArray, trim: FloatArray,
        isMoving: Boolean,
        tSec: Float,
        phaseOffset: Float
    ) {
        val yaw = (kotlin.math.atan2((0f - x).toDouble(), (-8.84f - z).toDouble()) * 180.0 / PI).toFloat()
        val cyc = sin(tSec * 11f + phaseOffset)
        val stride = if (isMoving) cyc * 34f else 0f
        val readyBounce = if (isMoving) 0f else sin(tSec * 3.4f + phaseOffset) * 2.5f

        resetRoot(x, 0.92f + if (isMoving) kotlin.math.abs(cyc) * 0.06f else 0f, z, yawDeg = yaw, scale = 0.98f)
        drawHumanoid(
            jersey = jersey, trim = trim, pants = jersey, helmetOrCap = trim,
            hasHelmet = false, hasPads = false, hasBatInRightHand = false,
            torsoLeanX = if (isMoving) 20f else 12f + readyBounce, torsoTwistY = 0f,
            leftArmX = -stride * 0.8f - 10f, rightArmX = stride * 0.8f - 10f, rightArmZ = 0f,
            leftForeX = -28f, rightForeX = -28f,
            leftLegX = stride, rightLegX = -stride,
            leftKneeX = if (isMoving) 26f else 14f, rightKneeX = if (isMoving) 26f else 14f
        )
    }

    fun drawUmpire(
        x: Float, z: Float,
        isWicketOut: Boolean,
        isSixSignal: Boolean,
        isWideSignal: Boolean
    ) {
        val rightArmX = if (isWicketOut || isSixSignal) -168f else -8f
        val leftArmX = if (isSixSignal) -168f else -8f
        val rightArmZ = if (isWideSignal) 82f else 0f
        val leftArmZ = if (isWideSignal) -82f else 0f

        resetRoot(x, 0.96f, z, yawDeg = 180f, scale = 1.02f)
        drawHumanoid(
            jersey = umpireShirt, trim = floatArrayOf(0.86f, 0.88f, 0.90f),
            pants = umpirePants, helmetOrCap = whitePad,
            hasHelmet = false, hasPads = false, hasBatInRightHand = false,
            torsoLeanX = 2f, torsoTwistY = 0f,
            leftArmX = leftArmX, rightArmX = rightArmX, leftArmZ = leftArmZ, rightArmZ = rightArmZ,
            leftForeX = -6f, rightForeX = -4f,
            leftLegX = 0f, rightLegX = 0f,
            leftKneeX = 4f, rightKneeX = 4f
        )
    }
}
