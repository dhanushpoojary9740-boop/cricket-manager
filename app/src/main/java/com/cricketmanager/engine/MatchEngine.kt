package com.cricketmanager.engine

import com.cricketmanager.model.GameState
import com.cricketmanager.model.JerseyKit
import com.cricketmanager.model.LeagueId
import com.cricketmanager.model.MatchFormat
import com.cricketmanager.model.MatchState
import com.cricketmanager.model.Player
import com.cricketmanager.model.PlayerRankingRow
import com.cricketmanager.model.PlayoffStage
import com.cricketmanager.model.SeasonFixture
import com.cricketmanager.model.TeamRankingRow
import com.cricketmanager.model.TimingGrade
import com.cricketmanager.nativeengine.ShotTrajectory3D
import com.cricketmanager.nativeengine.SolvedDelivery3D
import kotlin.math.abs

/**
 * Slim compatibility facade (v9.0.0-coach).
 * All real engine logic now lives cleanly inside CoachEngine & MatchSimEngine.
 */
object MatchEngine {
    val latestDelivery3D: SolvedDelivery3D?
        get() = MatchSimEngine.latestDelivery3D
    val latestShot3D: ShotTrajectory3D?
        get() = MatchSimEngine.latestShot3D

    fun createNewGame(): GameState = CoachEngine.createNewCareer()
    fun activeBattingOrder(state: GameState): List<Player> = CoachEngine.resolvePlayingXI(state)
    fun resolveTeamKit(state: GameState, teamId: String): JerseyKit = CoachEngine.resolveTeamKit(state, teamId)
    fun saveCustomKit(state: GameState, teamId: String, kit: JerseyKit): GameState = CoachEngine.saveCustomKit(state, teamId, kit)
    fun resetCustomKit(state: GameState, teamId: String): GameState = CoachEngine.resetCustomKit(state, teamId)
    fun saveEditedPlayer(state: GameState, edited: Player): GameState = CoachEngine.saveEditedPlayer(state, edited)
    fun buildInitialTeamRankings(): List<TeamRankingRow> = CoachEngine.buildInitialTeamRankings()
    fun effectiveTeamRankings(state: GameState): List<TeamRankingRow> = CoachEngine.effectiveTeamRankings(state)
    fun topPlayerRankings(state: GameState): Triple<List<PlayerRankingRow>, List<PlayerRankingRow>, List<PlayerRankingRow>> = CoachEngine.topPlayerRankings(state)
    fun generateSeasonFixtures(leagueId: LeagueId, userTeamId: String): List<SeasonFixture> = CoachEngine.generateSeasonFixtures(leagueId, userTeamId)
    fun createFreshMatch(state: GameState, forcedOpponentId: String? = null, fixtureId: String = "", stage: PlayoffStage = PlayoffStage.LEAGUE, userBatsFirst: Boolean = true): MatchState =
        MatchSimEngine.createFreshMatch(state, forcedOpponentId, fixtureId, stage, userBatsFirst)
    fun switchLeagueOrTeam(current: GameState, leagueId: LeagueId, teamId: String, oversPerMatch: Int = current.selectedOversPerMatch, matchFormat: MatchFormat = MatchFormat.fromOvers(oversPerMatch)): GameState =
        CoachEngine.switchLeagueOrTeam(current, leagueId, teamId, oversPerMatch, matchFormat)
    fun startNextSeason(current: GameState): GameState = CoachEngine.startNextSeason(current)
    fun simulateAiRoundStandalone(state: GameState): GameState = MatchSimEngine.simulateAiRoundStandalone(state)

    // Retained solely if legacy TimingMeterBar.kt remains in repository
    fun evaluateTiming(accuracyPos: Float): TimingGrade {
        val d = abs(accuracyPos - 0.5f)
        return when {
            d <= 0.085f -> TimingGrade.PERFECT
            d <= 0.21f -> TimingGrade.GOOD
            d <= 0.36f -> TimingGrade.EARLY_LATE
            else -> TimingGrade.EDGE
        }
    }
}
