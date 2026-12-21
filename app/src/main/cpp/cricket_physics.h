#pragma once

#include <cstdint>

namespace cricket_native {

constexpr int kMaxTrajectoryPoints = 48;
constexpr float kPitchLengthMeters = 20.12f;   // 22 yards popping crease to popping crease ~17.68m, stump-to-stump 20.12m
constexpr float kStumpWidthHalf = 0.1143f;     // Total width 9 in = 0.2286 m
constexpr float kStumpHeight = 0.711f;         // 28 in = 0.711 m
constexpr float kBallRadius = 0.036f;

struct Vec3 {
    float x;
    float y;
    float z;
};

struct DeliveryInput {
    float speed_kmh;        // Release speed (e.g. 82..152)
    float line_bias;        // -1 (wide off) .. +1 (down leg)
    float length_ratio;     // 0.25 (bouncer) .. 0.92 (yorker)
    float swing_factor;     // Aerodynamic seam/swing/spin factor
    float pitch_wear;       // 0..100
    int   pitch_type;       // 0=Flat, 1=Green, 2=Dusty/Turner, 3=Balanced
    int   weather;          // 0=Sunny, 1=Overcast, 2=Humid/Dew
    int   is_pace;          // 1=pace, 0=spin
    uint64_t seed;
};

struct DeliveryResult {
    int   point_count;
    float traj_xyz[kMaxTrajectoryPoints * 3]; // World coords: x=lateral, y=height, z=along pitch (+10.06 bowler -> -10.06 batter)
    float bounce_x;
    float bounce_z;
    float pitch_x_norm;     // Normalized -0.9..+0.9 for Hawk-Eye
    float pitch_y_norm;     // Normalized 0.25..0.95 for Hawk-Eye
    float swing_offset_norm;
    float impact_x;         // At batter crease (z = -8.84m)
    float impact_y;         // Height at batter crease
    float stump_x;          // Projected at stumps (z = -10.06m)
    float stump_y;          // Projected height at stumps
    float bounce_speed_kmh;
    float deviation_deg;
    int   hitting_stumps;   // 1 if squarely hitting, 2 if clipping (umpire's call), 0 if missing
    int   pitching_inline;  // 1 in line, 0 outside
    int   impact_inline;    // 1 in line, 0 outside
};

struct ShotInput {
    float speed_kmh;        // Exit velocity proxy derived from timing/aggression
    float launch_deg;       // Elevation angle in degrees
    float azimuth_deg;      // Horizontal direction in degrees
    float spin_rpm;         // Top/back spin
    int   weather;
};

struct ShotResult {
    int   point_count;
    float traj_xyz[kMaxTrajectoryPoints * 3];
    float carry_meters;
    float apex_meters;
    float flight_seconds;
};

struct MonteCarloInput {
    int runs;
    int wickets;
    int max_wickets;
    int balls_bowled;
    int max_balls;
    int innings_number;
    int target;
    int is_user_batting;
    int pitch_type;
    int weather;
    int batting_skill;      // 25..99
    int bowling_skill;      // 25..99
    int iterations;         // e.g. 1500
    uint64_t seed;
};

struct MonteCarloResult {
    float user_win_prob;    // 0..1
    float tie_prob;         // 0..1
    float expected_score;
    float p10_score;
    float p50_score;
    float p90_score;
    int   iterations_run;
};

DeliveryResult SolveDeliveryRK4(const DeliveryInput& in) noexcept;
ShotResult SolveShotProjectileRK4(const ShotInput& in) noexcept;
MonteCarloResult RunMonteCarlo(const MonteCarloInput& in) noexcept;

} // namespace cricket_native
