#include "cricket_physics.h"

#include <algorithm>
#include <array>
#include <cmath>
#include <cstddef>

namespace cricket_native {

namespace {

constexpr float kPi = 3.14159265358979323846f;
constexpr float kGravity = 9.80665f;
constexpr float kBallMassKg = 0.160f;
constexpr float kBallCrossSection = kPi * kBallRadius * kBallRadius;
constexpr float kBowlerReleaseZ = 8.95f;
constexpr float kBatterCreaseZ = -8.84f;
constexpr float kBatterStumpsZ = -10.06f;

struct SplitMix64 {
    uint64_t state;
    explicit constexpr SplitMix64(uint64_t seed) noexcept : state(seed == 0 ? 0x9E3779B97F4A7C15ULL : seed) {}
    uint64_t next_u64() noexcept {
        uint64_t z = (state += 0x9E3779B97F4A7C15ULL);
        z = (z ^ (z >> 30)) * 0xBF58476D1CE4E5B9ULL;
        z = (z ^ (z >> 27)) * 0x94D049BB133111EBULL;
        return z ^ (z >> 31);
    }
    float next_float() noexcept {
        return static_cast<float>(next_u64() >> 40) * (1.0f / 16777216.0f);
    }
};

struct State {
    float x, y, z;
    float vx, vy, vz;
};

struct Deriv {
    float dx, dy, dz;
    float dvx, dvy, dvz;
};

inline float clampf(float v, float lo, float hi) noexcept {
    return std::max(lo, std::min(hi, v));
}

Deriv EvalAero(const State& s, float air_density, float cd, float omega_x, float omega_y) noexcept {
    const float speed = std::sqrt(s.vx * s.vx + s.vy * s.vy + s.vz * s.vz);
    const float drag_coeff = (0.5f * air_density * cd * kBallCrossSection) / kBallMassKg;
    const float drag = drag_coeff * speed;

    // Magnus acceleration ~ k * (omega x v)
    constexpr float kMagnus = 0.000185f;
    const float mx = kMagnus * (omega_y * s.vz);
    const float my = -kMagnus * (omega_x * s.vz);
    const float mz = 0.0f;

    return Deriv{
        s.vx, s.vy, s.vz,
        -drag * s.vx + mx,
        -kGravity - drag * s.vy + my,
        -drag * s.vz + mz
    };
}

State RK4Step(const State& s, float dt, float air_density, float cd, float omega_x, float omega_y) noexcept {
    auto add = [](const State& a, const Deriv& d, float h) noexcept -> State {
        return State{
            a.x + d.dx * h, a.y + d.dy * h, a.z + d.dz * h,
            a.vx + d.dvx * h, a.vy + d.dvy * h, a.vz + d.dvz * h
        };
    };

    const Deriv k1 = EvalAero(s, air_density, cd, omega_x, omega_y);
    const Deriv k2 = EvalAero(add(s, k1, dt * 0.5f), air_density, cd, omega_x, omega_y);
    const Deriv k3 = EvalAero(add(s, k2, dt * 0.5f), air_density, cd, omega_x, omega_y);
    const Deriv k4 = EvalAero(add(s, k3, dt), air_density, cd, omega_x, omega_y);

    const float h6 = dt / 6.0f;
    return State{
        s.x + h6 * (k1.dx + 2.0f * k2.dx + 2.0f * k3.dx + k4.dx),
        s.y + h6 * (k1.dy + 2.0f * k2.dy + 2.0f * k3.dy + k4.dy),
        s.z + h6 * (k1.dz + 2.0f * k2.dz + 2.0f * k3.dz + k4.dz),
        s.vx + h6 * (k1.dvx + 2.0f * k2.dvx + 2.0f * k3.dvx + k4.dvx),
        s.vy + h6 * (k1.dvy + 2.0f * k2.dvy + 2.0f * k3.dvy + k4.dvy),
        s.vz + h6 * (k1.dvz + 2.0f * k2.dvz + 2.0f * k3.dvz + k4.dvz)
    };
}

} // namespace

DeliveryResult SolveDeliveryRK4(const DeliveryInput& in) noexcept {
    DeliveryResult out{};
    SplitMix64 rng(in.seed);

    const float speed_ms = clampf(in.speed_kmh, 68.0f, 158.0f) / 3.6f;
    const float air_density = (in.weather == 1) ? 1.26f : ((in.weather == 2) ? 1.21f : 1.19f);
    const float cd = (in.is_pace != 0) ? 0.45f : 0.50f;
    const float wear_norm = clampf(in.pitch_wear, 0.0f, 100.0f) / 100.0f;

    // Restitution & surface friction by pitch type + wear
    float restitution = 0.62f;
    float grip = 0.45f;
    switch (in.pitch_type) {
        case 0: restitution = 0.60f; grip = 0.34f; break; // Flat deck
        case 1: restitution = 0.68f; grip = 0.52f; break; // Green top (extra carry/seam)
        case 2: restitution = 0.54f; grip = 0.72f; break; // Dusty turner (extra spin grip)
        default: restitution = 0.62f; grip = 0.46f; break;
    }
    if (in.weather == 2) { // Humid/dew reduces spin grip
        grip *= 0.80f;
    }
    grip += wear_norm * ((in.is_pace != 0) ? 0.08f : 0.24f);

    // Release point (slightly wide of bowler stumps)
    const float release_x = (rng.next_float() < 0.5f ? -0.26f : 0.26f);
    const float release_y = (in.is_pace != 0) ? 2.08f : 2.24f;
    const float target_bounce_z = kBowlerReleaseZ - clampf(in.length_ratio, 0.25f, 0.94f) * (kBowlerReleaseZ - kBatterCreaseZ);
    const float target_bounce_x = clampf(in.line_bias, -0.9f, 0.9f) * 0.42f + (rng.next_float() - 0.5f) * 0.12f;

    // Solve approximate initial vertical velocity to hit target_bounce_z
    const float dz_bounce = kBowlerReleaseZ - target_bounce_z;
    const float t_approx = std::max(0.08f, dz_bounce / (speed_ms * 0.92f));
    const float init_vy = (0.0f - release_y + 0.5f * kGravity * t_approx * t_approx) / t_approx;
    const float init_vx = (target_bounce_x - release_x) / t_approx;
    const float horiz_sq = std::max(1.0f, speed_ms * speed_ms - init_vy * init_vy - init_vx * init_vx);
    const float init_vz = -std::sqrt(horiz_sq);

    // Angular spin / swing vector (rad/s)
    const float side_sign = (rng.next_float() < 0.5f) ? 1.0f : -1.0f;
    const float overcast_mult = (in.weather == 1 && in.is_pace != 0) ? 1.38f : 1.0f;
    const float omega_y = side_sign * clampf(in.swing_factor, 0.1f, 2.0f) * overcast_mult * (in.is_pace != 0 ? 34.0f : 72.0f);
    const float omega_x = (in.is_pace != 0) ? -28.0f : 90.0f; // top-spin dip for spinners

    State s{release_x, release_y, kBowlerReleaseZ, init_vx, init_vy, init_vz};
    std::array<Vec3, 180> raw_pts{};
    int raw_count = 0;

    bool bounced = false;
    bool recorded_impact = false;
    float bounce_x = target_bounce_x;
    float bounce_z = target_bounce_z;
    float impact_x = target_bounce_x;
    float impact_y = 0.35f;
    float bounce_speed = in.speed_kmh * 0.85f;

    constexpr float kDt = 0.004f;
    for (int step = 0; step < 360 && s.z >= kBatterStumpsZ - 0.1f; ++step) {
        if (step % 2 == 0 && raw_count < static_cast<int>(raw_pts.size())) {
            raw_pts[raw_count++] = Vec3{s.x, std::max(kBallRadius, s.y), s.z};
        }

        const float prev_z = s.z;
        const float prev_x = s.x;
        const float prev_y = s.y;
        s = RK4Step(s, kDt, air_density, cd, omega_x, omega_y);

        // Bounce detection at pitch surface
        if (!bounced && s.y <= kBallRadius) {
            bounced = true;
            s.y = kBallRadius;
            bounce_x = s.x;
            bounce_z = s.z;
            bounce_speed = std::sqrt(s.vx * s.vx + s.vy * s.vy + s.vz * s.vz) * 3.6f;

            // Surface restitution + spin/seam lateral deviation kick
            s.vy = -s.vy * restitution;
            s.vz *= (1.0f - grip * 0.14f);
            const float seam_kick = side_sign * grip * clampf(in.swing_factor, 0.1f, 1.8f) *
                                    (in.is_pace != 0 ? 0.55f : 1.05f);
            s.vx += seam_kick;
        }

        // Sample batter crease impact
        if (!recorded_impact && prev_z >= kBatterCreaseZ && s.z < kBatterCreaseZ) {
            recorded_impact = true;
            const float f = (prev_z - kBatterCreaseZ) / std::max(0.0001f, prev_z - s.z);
            impact_x = prev_x + (s.x - prev_x) * f;
            impact_y = std::max(kBallRadius, prev_y + (s.y - prev_y) * f);
        }
    }

    if (raw_count < static_cast<int>(raw_pts.size())) {
        raw_pts[raw_count++] = Vec3{s.x, std::max(kBallRadius, s.y), s.z};
    }

    // Resample uniformly into kMaxTrajectoryPoints points
    const int out_pts = std::min(kMaxTrajectoryPoints, std::max(2, raw_count));
    for (int i = 0; i < out_pts; ++i) {
        const float u = static_cast<float>(i) / static_cast<float>(out_pts - 1);
        const int idx = std::min(raw_count - 1, static_cast<int>(std::round(u * static_cast<float>(raw_count - 1))));
        out.traj_xyz[i * 3 + 0] = raw_pts[idx].x;
        out.traj_xyz[i * 3 + 1] = raw_pts[idx].y;
        out.traj_xyz[i * 3 + 2] = raw_pts[idx].z;
    }

    out.point_count = out_pts;
    out.bounce_x = bounce_x;
    out.bounce_z = bounce_z;
    out.pitch_x_norm = clampf(bounce_x / 0.55f, -0.90f, 0.90f);
    out.pitch_y_norm = clampf((kBowlerReleaseZ - bounce_z) / (kBowlerReleaseZ - kBatterCreaseZ), 0.25f, 0.94f);
    out.swing_offset_norm = clampf((s.x - bounce_x) / 0.45f, -0.85f, 0.85f);
    out.impact_x = impact_x;
    out.impact_y = impact_y;
    out.stump_x = s.x;
    out.stump_y = std::max(0.0f, s.y);
    out.bounce_speed_kmh = bounce_speed;
    out.deviation_deg = std::atan2(s.x - bounce_x, std::max(0.5f, bounce_z - s.z)) * (180.0f / kPi);

    out.pitching_inline = (std::fabs(bounce_x) <= kStumpWidthHalf + 0.08f) ? 1 : 0;
    out.impact_inline = (std::fabs(impact_x) <= kStumpWidthHalf + 0.03f) ? 1 : 0;

    const float abs_sx = std::fabs(out.stump_x);
    if (abs_sx <= kStumpWidthHalf && out.stump_y <= kStumpHeight - 0.04f) {
        out.hitting_stumps = 1; // Squarely hitting
    } else if (abs_sx <= kStumpWidthHalf + kBallRadius && out.stump_y <= kStumpHeight + kBallRadius) {
        out.hitting_stumps = 2; // Clipping — Umpire's Call
    } else {
        out.hitting_stumps = 0; // Missing
    }

    return out;
}

ShotResult SolveShotProjectileRK4(const ShotInput& in) noexcept {
    ShotResult out{};
    const float speed_ms = clampf(in.speed_kmh, 25.0f, 175.0f) / 3.6f;
    const float launch_rad = clampf(in.launch_deg, 3.0f, 68.0f) * (kPi / 180.0f);
    const float az_rad = in.azimuth_deg * (kPi / 180.0f);
    const float air_density = (in.weather == 1) ? 1.25f : 1.19f;

    State s{
        0.0f,
        0.85f,
        kBatterCreaseZ,
        speed_ms * std::cos(launch_rad) * std::cos(az_rad),
        speed_ms * std::sin(launch_rad),
        speed_ms * std::cos(launch_rad) * std::sin(az_rad)
    };

    const float omega_x = in.spin_rpm * (2.0f * kPi / 60.0f);
    std::array<Vec3, 240> raw_pts{};
    int raw_count = 0;
    float apex = s.y;
    float t = 0.0f;
    constexpr float kDt = 0.015f;

    for (int step = 0; step < 480; ++step) {
        if (step % 2 == 0 && raw_count < static_cast<int>(raw_pts.size())) {
            raw_pts[raw_count++] = Vec3{s.x, std::max(0.05f, s.y), s.z};
        }
        s = RK4Step(s, kDt, air_density, 0.46f, omega_x * 0.2f, 0.0f);
        t += kDt;
        if (s.y > apex) apex = s.y;
        if (s.y <= kBallRadius && t > 0.08f) {
            if (raw_count < static_cast<int>(raw_pts.size())) {
                raw_pts[raw_count++] = Vec3{s.x, kBallRadius, s.z};
            }
            break;
        }
    }

    const float carry = std::hypot(s.x, s.z - kBatterCreaseZ);
    const int out_pts = std::min(kMaxTrajectoryPoints, std::max(2, raw_count));
    for (int i = 0; i < out_pts; ++i) {
        const float u = static_cast<float>(i) / static_cast<float>(out_pts - 1);
        const int idx = std::min(raw_count - 1, static_cast<int>(std::round(u * static_cast<float>(raw_count - 1))));
        out.traj_xyz[i * 3 + 0] = raw_pts[idx].x;
        out.traj_xyz[i * 3 + 1] = raw_pts[idx].y;
        out.traj_xyz[i * 3 + 2] = raw_pts[idx].z;
    }

    out.point_count = out_pts;
    out.carry_meters = carry;
    out.apex_meters = apex;
    out.flight_seconds = t;
    return out;
}

MonteCarloResult RunMonteCarlo(const MonteCarloInput& in) noexcept {
    MonteCarloResult out{};
    const int iters = std::max(64, std::min(4000, in.iterations));
    const int rem_balls = std::max(0, in.max_balls - in.balls_bowled);
    const int max_wkts = std::max(1, in.max_wickets);

    if (rem_balls == 0 || in.wickets >= max_wkts) {
        float win = 0.5f;
        float tie = 0.0f;
        if (in.innings_number == 2 && in.target > 0) {
            if (in.runs >= in.target) win = (in.is_user_batting != 0) ? 1.0f : 0.0f;
            else if (in.runs == in.target - 1) { win = 0.5f; tie = 1.0f; }
            else win = (in.is_user_batting != 0) ? 0.0f : 1.0f;
        }
        out.user_win_prob = win;
        out.tie_prob = tie;
        out.expected_score = static_cast<float>(in.runs);
        out.p10_score = static_cast<float>(in.runs);
        out.p50_score = static_cast<float>(in.runs);
        out.p90_score = static_cast<float>(in.runs);
        out.iterations_run = 1;
        return out;
    }

    SplitMix64 rng(in.seed ^ 0xD1B54A32D192ED03ULL);
    const float pitch_bat_bonus = (in.pitch_type == 0) ? 0.07f : ((in.pitch_type == 1 || in.pitch_type == 2) ? -0.05f : 0.01f);
    const float weather_bat_bonus = (in.weather == 1) ? -0.03f : ((in.weather == 2) ? 0.03f : 0.0f);
    const float skill_gap = clampf((static_cast<float>(in.batting_skill - in.bowling_skill)) / 100.0f, -0.45f, 0.45f);

    const float base_wkt = clampf(0.052f - skill_gap * 0.042f - pitch_bat_bonus * 0.25f, 0.018f, 0.14f);
    const float base_six = clampf(0.052f + skill_gap * 0.048f + pitch_bat_bonus * 0.65f + weather_bat_bonus, 0.015f, 0.18f);
    const float base_four = clampf(0.105f + skill_gap * 0.058f + pitch_bat_bonus * 0.75f + weather_bat_bonus, 0.04f, 0.24f);

    std::array<int, 4000> finals{};
    int user_wins = 0;
    int ties = 0;
    double sum_score = 0.0;

    // Par total for 1st innings comparison when chasing hasn't started yet
    const float par_per_ball = (in.pitch_type == 0) ? 1.66f : ((in.pitch_type == 1 || in.pitch_type == 2) ? 1.24f : 1.44f);
    const float par_total = par_per_ball * static_cast<float>(in.max_balls);

    for (int i = 0; i < iters; ++i) {
        int r = in.runs;
        int w = in.wickets;

        for (int b = 0; b < rem_balls && w < max_wkts; ++b) {
            const float progress = static_cast<float>(in.balls_bowled + b) / static_cast<float>(std::max(1, in.max_balls));
            const float death_boost = (progress > 0.72f) ? 1.16f : 1.0f;
            const float tail_drag = (w >= max_wkts - 3) ? 0.68f : 1.0f;

            const float p_wkt = base_wkt * (death_boost * 1.05f) * (w >= max_wkts - 3 ? 1.35f : 1.0f);
            const float p_six = base_six * death_boost * tail_drag;
            const float p_four = base_four * death_boost * tail_drag;
            const float p_two = 0.08f;
            const float p_one = 0.34f;

            const float u = rng.next_float();
            if (u < p_wkt) {
                ++w;
            } else if (u < p_wkt + p_six) {
                r += 6;
            } else if (u < p_wkt + p_six + p_four) {
                r += 4;
            } else if (u < p_wkt + p_six + p_four + p_two) {
                r += 2;
            } else if (u < p_wkt + p_six + p_four + p_two + p_one) {
                r += 1;
            }

            if (in.innings_number == 2 && in.target > 0 && r >= in.target) {
                break;
            }
        }

        finals[i] = r;
        sum_score += r;

        bool bat_wins = false;
        bool is_tie = false;
        if (in.innings_number == 2 && in.target > 0) {
            if (r >= in.target) bat_wins = true;
            else if (r == in.target - 1) is_tie = true;
        } else {
            // 1st innings probabilistic win against par_total
            const float margin = static_cast<float>(r) - par_total;
            const float prob = 1.0f / (1.0f + std::exp(-margin / std::max(8.0f, par_total * 0.12f)));
            bat_wins = rng.next_float() < prob;
        }

        if (is_tie) {
            ++ties;
        } else if ((in.is_user_batting != 0) == bat_wins) {
            ++user_wins;
        }
    }

    std::sort(finals.begin(), finals.begin() + iters);
    out.user_win_prob = (static_cast<float>(user_wins) + 0.5f * static_cast<float>(ties)) / static_cast<float>(iters);
    out.tie_prob = static_cast<float>(ties) / static_cast<float>(iters);
    out.expected_score = static_cast<float>(sum_score / static_cast<double>(iters));
    out.p10_score = static_cast<float>(finals[iters / 10]);
    out.p50_score = static_cast<float>(finals[iters / 2]);
    out.p90_score = static_cast<float>(finals[(iters * 9) / 10]);
    out.iterations_run = iters;
    return out;
}


namespace {

void SimulateSingleInningsAI(
    const int bat_ratings[kAiTeamSize],
    const int bwl_ratings[kAiTeamSize],
    const int bwl_is_pace[kAiTeamSize],
    int max_overs,
    int pitch_type,
    int weather,
    int is_test,
    int innings_num,
    int target,
    int& out_runs,
    int& out_wkts,
    int& out_balls,
    int bat_runs[kAiTeamSize],
    int bat_balls[kAiTeamSize],
    int bwl_wkts[kAiTeamSize],
    int bwl_runs[kAiTeamSize],
    int bwl_balls[kAiTeamSize],
    SplitMix64& rng
) noexcept {
    const int overs_clamped = std::max(1, std::min(90, max_overs));
    const int max_balls = overs_clamped * 6;
    const int max_overs_per_bowler = (is_test != 0) ? 30 : std::max(1, (overs_clamped + 4) / 5);

    // Choose top 5 bowlers sorted by bowling skill (indices into bowling team)
    std::array<int, kAiTeamSize> bowl_order{};
    for (int i = 0; i < kAiTeamSize; ++i) bowl_order[i] = i;
    std::sort(bowl_order.begin(), bowl_order.end(), [&](int x, int y) {
        return bwl_ratings[x] > bwl_ratings[y];
    });
    const int active_bowlers = std::min(kAiTeamSize, (overs_clamped >= 20) ? 5 : 4);

    int striker = 0;
    int non_striker = 1;
    int next_bat = 2;
    int runs = 0;
    int wkts = 0;
    int last_bowler = -1;
    int cur_bowler = bowl_order[0];
    int balls = 0;

    // Pitch bonuses matching MatchEngine.kt
    const int pitch_bat_b = (pitch_type == 0) ? 10 : ((pitch_type == 1) ? -6 : ((pitch_type == 2) ? -7 : 2));
    const int pitch_pace_b = (pitch_type == 0) ? -4 : ((pitch_type == 1) ? 12 : ((pitch_type == 2) ? -3 : 3));
    const int pitch_spin_b = (pitch_type == 0) ? -4 : ((pitch_type == 1) ? -3 : ((pitch_type == 2) ? 13 : 3));

    const float test_tempo = (is_test != 0) ? 0.36f : 1.0f;
    const float test_wkt_calm = (is_test != 0) ? 0.34f : 1.0f;

    for (int b = 0; b < max_balls && wkts < kAiTeamSize - 1; ++b) {
        if (b % 6 == 0) {
            // Pick an eligible bowler who didn't bowl last over and is under quota
            int chosen = -1;
            int start_slot = (b / 6) % active_bowlers;
            for (int k = 0; k < active_bowlers; ++k) {
                const int cand = bowl_order[(start_slot + k) % active_bowlers];
                if (cand != last_bowler && (bwl_balls[cand] / 6) < max_overs_per_bowler) {
                    chosen = cand;
                    break;
                }
            }
            if (chosen < 0) {
                chosen = (bowl_order[0] != last_bowler) ? bowl_order[0] : bowl_order[1];
            }
            cur_bowler = chosen;
        }

        const bool is_pace = (bwl_is_pace[cur_bowler] != 0);
        const int b_skill = std::max(25, std::min(99, bat_ratings[striker] + pitch_bat_b));
        const int bw_bonus = is_pace ? pitch_pace_b : pitch_spin_b;
        const int bw_skill = std::max(25, std::min(99, bwl_ratings[cur_bowler] + bw_bonus));
        const float gap = static_cast<float>(b_skill - bw_skill) / 100.0f;

        const float progress = static_cast<float>(b) / static_cast<float>(max_balls);
        const bool is_pp = (is_test == 0) && (progress < 0.30f);
        const bool is_death = (is_test == 0) && (progress > 0.72f);

        float agg = 1.0f;
        if (innings_num == 2 && target > 0) {
            const float rem_overs = std::max(0.167f, static_cast<float>(max_balls - b) / 6.0f);
            const float rrr = static_cast<float>(std::max(0, target - runs)) / rem_overs;
            if (rrr > 11.5f) agg = 1.38f;
            else if (rrr > 9.2f) agg = 1.20f;
            else if (rrr < 6.5f) agg = 0.94f;
        } else if (is_pp) {
            agg = 1.10f;
        } else if (is_death) {
            agg = 1.24f;
        }

        const float swing_wkt = (weather == 1 && is_pace) ? 1.16f : 1.0f;
        const float dew_bdy = (weather == 2 && !is_pace && innings_num == 2) ? 1.16f : 1.0f;

        const float p_wkt = clampf(0.046f - gap * 0.036f, 0.014f, 0.135f) * (0.72f + agg * 0.30f) * swing_wkt * test_wkt_calm;
        const float p_six = clampf(0.052f + gap * 0.050f, 0.015f, 0.19f) * agg * dew_bdy * test_tempo;
        const float p_four = clampf(0.112f + gap * 0.062f, 0.045f, 0.26f) * agg * dew_bdy * test_tempo;
        const float p_two = 0.10f * test_tempo;
        const float p_one = 0.34f;

        // Occasional wide/no-ball extra (keeps totals realistic)
        const float ex = rng.next_float();
        if (ex < 0.032f) {
            runs += 1;
            bwl_runs[cur_bowler] += 1;
            if (innings_num == 2 && target > 0 && runs >= target) {
                break;
            }
            // Retry legal delivery slot
            --b;
            continue;
        }

        ++balls;
        bat_balls[striker] += 1;
        bwl_balls[cur_bowler] += 1;

        const float u = rng.next_float();
        if (u < p_wkt) {
            ++wkts;
            bwl_wkts[cur_bowler] += 1;
            if (next_bat < kAiTeamSize) {
                striker = next_bat++;
            }
        } else {
            int scored = 0;
            if (u < p_wkt + p_six) scored = 6;
            else if (u < p_wkt + p_six + p_four) scored = 4;
            else if (u < p_wkt + p_six + p_four + p_two) scored = 2;
            else if (u < p_wkt + p_six + p_four + p_two + p_one) scored = 1;

            runs += scored;
            bat_runs[striker] += scored;
            bwl_runs[cur_bowler] += scored;

            if (scored % 2 == 1) {
                std::swap(striker, non_striker);
            }
        }

        if (innings_num == 2 && target > 0 && runs >= target) {
            break;
        }

        if (balls % 6 == 0) {
            last_bowler = cur_bowler;
            std::swap(striker, non_striker);
        }
    }

    out_runs = runs;
    out_wkts = wkts;
    out_balls = balls;
}

} // namespace

AiFixtureResult SimulateFixtureAIMatch(const AiFixtureInput& in) noexcept {
    AiFixtureResult res{};
    SplitMix64 rng(in.seed ^ 0x94D049BB133111EBULL);

    SimulateSingleInningsAI(
        in.bat_a, in.bwl_b, in.pace_b,
        in.max_overs, in.pitch_type, in.weather, in.is_test,
        1, 0,
        res.runs_a, res.wkts_a, res.balls_a,
        res.a_bat_runs, res.a_bat_balls,
        res.b_bwl_wkts, res.b_bwl_runs, res.b_bwl_balls,
        rng
    );

    const int target = res.runs_a + 1;
    SimulateSingleInningsAI(
        in.bat_b, in.bwl_a, in.pace_a,
        in.max_overs, in.pitch_type, in.weather, in.is_test,
        2, target,
        res.runs_b, res.wkts_b, res.balls_b,
        res.b_bat_runs, res.b_bat_balls,
        res.a_bwl_wkts, res.a_bwl_runs, res.a_bwl_balls,
        rng
    );

    if (res.runs_a > res.runs_b) {
        res.winner = 0;
    } else if (res.runs_b > res.runs_a) {
        res.winner = 1;
    } else {
        res.winner = 2; // Tie
    }

    // SA20 bonus point rule: winner earns +1 BP if winning RR >= 1.25x loser RR
    if (in.is_sa20 != 0 && res.winner != 2) {
        const int full_balls = std::max(6, in.max_overs * 6);
        const int eff_balls_a = (res.wkts_a >= kAiTeamSize - 1) ? full_balls : std::max(1, res.balls_a);
        const int eff_balls_b = (res.wkts_b >= kAiTeamSize - 1) ? full_balls : std::max(1, res.balls_b);
        const float rr_a = static_cast<float>(res.runs_a) / (static_cast<float>(eff_balls_a) / 6.0f);
        const float rr_b = static_cast<float>(res.runs_b) / (static_cast<float>(eff_balls_b) / 6.0f);
        if ((res.winner == 0 && rr_b > 0.0f && rr_a >= 1.25f * rr_b) ||
            (res.winner == 1 && rr_a > 0.0f && rr_b >= 1.25f * rr_a)) {
            res.bonus_point_winner = 1;
        }
    }

    return res;
}

} // namespace cricket_native
