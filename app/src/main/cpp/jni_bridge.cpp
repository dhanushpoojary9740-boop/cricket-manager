#include <jni.h>
#include "cricket_physics.h"

#include <array>
#include <cstdint>

extern "C" {

JNIEXPORT jstring JNICALL
Java_com_cricketmanager_nativeengine_NativePhysicsBridge_nativeEngineInfo(
    JNIEnv* env,
    jobject /* thiz */
) {
    return env->NewStringUTF("C++20 NDK RK4 + Monte Carlo");
}

JNIEXPORT jfloatArray JNICALL
Java_com_cricketmanager_nativeengine_NativePhysicsBridge_nativeSolveDelivery(
    JNIEnv* env,
    jobject /* thiz */,
    jfloat speedKmh,
    jfloat lineBias,
    jfloat lengthRatio,
    jfloat swingFactor,
    jfloat pitchWear,
    jint pitchType,
    jint weather,
    jint isPace,
    jlong seed
) {
    using namespace cricket_native;
    DeliveryInput in{
        speedKmh, lineBias, lengthRatio, swingFactor, pitchWear,
        pitchType, weather, isPace, static_cast<uint64_t>(seed)
    };
    const DeliveryResult r = SolveDeliveryRK4(in);

    // Pack 15 metadata floats + (kMaxTrajectoryPoints * 3) xyz floats
    constexpr int kHeader = 15;
    constexpr int kTotal = kHeader + kMaxTrajectoryPoints * 3;
    std::array<jfloat, kTotal> buf{};
    buf[0] = static_cast<jfloat>(r.point_count);
    buf[1] = r.bounce_x;
    buf[2] = r.bounce_z;
    buf[3] = r.pitch_x_norm;
    buf[4] = r.pitch_y_norm;
    buf[5] = r.swing_offset_norm;
    buf[6] = r.impact_x;
    buf[7] = r.impact_y;
    buf[8] = r.stump_x;
    buf[9] = r.stump_y;
    buf[10] = r.bounce_speed_kmh;
    buf[11] = r.deviation_deg;
    buf[12] = static_cast<jfloat>(r.hitting_stumps);
    buf[13] = static_cast<jfloat>(r.pitching_inline);
    buf[14] = static_cast<jfloat>(r.impact_inline);

    for (int i = 0; i < r.point_count * 3; ++i) {
        buf[kHeader + i] = r.traj_xyz[i];
    }

    jfloatArray out = env->NewFloatArray(kTotal);
    if (out != nullptr) {
        env->SetFloatArrayRegion(out, 0, kTotal, buf.data());
    }
    return out;
}

JNIEXPORT jfloatArray JNICALL
Java_com_cricketmanager_nativeengine_NativePhysicsBridge_nativeSolveShot(
    JNIEnv* env,
    jobject /* thiz */,
    jfloat speedKmh,
    jfloat launchDeg,
    jfloat azimuthDeg,
    jfloat spinRpm,
    jint weather
) {
    using namespace cricket_native;
    ShotInput in{speedKmh, launchDeg, azimuthDeg, spinRpm, weather};
    const ShotResult r = SolveShotProjectileRK4(in);

    constexpr int kHeader = 4;
    constexpr int kTotal = kHeader + kMaxTrajectoryPoints * 3;
    std::array<jfloat, kTotal> buf{};
    buf[0] = static_cast<jfloat>(r.point_count);
    buf[1] = r.carry_meters;
    buf[2] = r.apex_meters;
    buf[3] = r.flight_seconds;
    for (int i = 0; i < r.point_count * 3; ++i) {
        buf[kHeader + i] = r.traj_xyz[i];
    }

    jfloatArray out = env->NewFloatArray(kTotal);
    if (out != nullptr) {
        env->SetFloatArrayRegion(out, 0, kTotal, buf.data());
    }
    return out;
}

JNIEXPORT jfloatArray JNICALL
Java_com_cricketmanager_nativeengine_NativePhysicsBridge_nativeRunMonteCarlo(
    JNIEnv* env,
    jobject /* thiz */,
    jint runs,
    jint wickets,
    jint maxWickets,
    jint ballsBowled,
    jint maxBalls,
    jint inningsNumber,
    jint target,
    jint isUserBatting,
    jint pitchType,
    jint weather,
    jint battingSkill,
    jint bowlingSkill,
    jint iterations,
    jlong seed
) {
    using namespace cricket_native;
    MonteCarloInput in{
        runs, wickets, maxWickets, ballsBowled, maxBalls,
        inningsNumber, target, isUserBatting, pitchType, weather,
        battingSkill, bowlingSkill, iterations, static_cast<uint64_t>(seed)
    };
    const MonteCarloResult r = RunMonteCarlo(in);
    const jfloat buf[7] = {
        r.user_win_prob,
        r.tie_prob,
        r.expected_score,
        r.p10_score,
        r.p50_score,
        r.p90_score,
        static_cast<jfloat>(r.iterations_run)
    };
    jfloatArray out = env->NewFloatArray(7);
    if (out != nullptr) {
        env->SetFloatArrayRegion(out, 0, 7, buf);
    }
    return out;
}

} // extern "C"
