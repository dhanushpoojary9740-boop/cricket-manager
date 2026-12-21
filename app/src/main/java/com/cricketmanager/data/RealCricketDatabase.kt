package com.cricketmanager.data

import com.cricketmanager.model.JerseyKit
import com.cricketmanager.model.JerseyPattern
import com.cricketmanager.model.LeagueId
import com.cricketmanager.model.Player
import com.cricketmanager.model.PlayerRole
import com.cricketmanager.model.MentorProfile
import com.cricketmanager.model.SponsorDeal
import com.cricketmanager.model.TeamClub
import com.cricketmanager.model.YouthProspect

object RealCricketDatabase {

    private fun p(
        id: String,
        name: String,
        country: String,
        role: PlayerRole,
        num: Int,
        age: Int,
        bat: Int,
        bwl: Int,
        fld: Int = 82,
        price: Double = 8.0,
        cap: Boolean = false,
        overseas: Boolean = false
    ) = Player(
        id = id,
        name = name,
        country = country,
        role = role,
        jerseyNumber = num,
        age = age,
        batting = bat,
        bowling = bwl,
        fielding = fld,
        priceCrores = price,
        isCaptain = cap,
        isOverseas = overseas
    )

    val allTeams: List<TeamClub> = listOf(
        // ==================== TATA IPL 2027 (ALL 10 REAL FRANCHISES) ====================
        TeamClub(
            id = "rcb",
            leagueId = LeagueId.IPL,
            name = "Royal Challengers Bengaluru",
            shortCode = "RCB",
            homeGround = "M. Chinnaswamy Stadium",
            city = "Bengaluru",
            titlesWon = 2,
            jersey = JerseyKit(0xFFB91C1C, 0xFF0A1328, 0xFFF5C451, 0xFFF5C451, JerseyPattern.ROYAL_CHEVRON, "QATAR"),
            squad = listOf(
                p("rcb_1", "Virat Kohli", "IND", PlayerRole.BATTER, 18, 38, 96, 35, 92, 21.0),
                p("rcb_2", "Phil Salt", "ENG", PlayerRole.WICKET_KEEPER, 28, 30, 89, 15, 86, 11.5, overseas = true),
                p("rcb_3", "Rajat Patidar", "IND", PlayerRole.BATTER, 97, 33, 88, 22, 85, 11.0, cap = true),
                p("rcb_4", "Venkatesh Iyer", "IND", PlayerRole.ALL_ROUNDER, 25, 31, 86, 62, 84, 14.0),
                p("rcb_5", "Jitesh Sharma", "IND", PlayerRole.WICKET_KEEPER, 55, 33, 84, 15, 86, 11.0),
                p("rcb_6", "Tim David", "AUS", PlayerRole.ALL_ROUNDER, 8, 30, 86, 52, 87, 6.0, overseas = true),
                p("rcb_7", "Krunal Pandya", "IND", PlayerRole.ALL_ROUNDER, 24, 35, 76, 81, 84, 5.75),
                p("rcb_8", "Tom Curran", "ENG", PlayerRole.ALL_ROUNDER, 59, 31, 72, 82, 81, 2.0, overseas = true),
                p("rcb_9", "Bhuvneshwar Kumar", "IND", PlayerRole.PACE_BOWLER, 15, 36, 42, 87, 80, 10.75),
                p("rcb_10", "Josh Hazlewood", "AUS", PlayerRole.PACE_BOWLER, 38, 35, 30, 93, 82, 12.5, overseas = true),
                p("rcb_11", "Rasikh Salam", "IND", PlayerRole.PACE_BOWLER, 74, 26, 30, 85, 79, 6.0),
                p("rcb_12", "Shahrukh Khan", "IND", PlayerRole.ALL_ROUNDER, 35, 31, 82, 52, 84, 1.6),
                p("rcb_13", "Suyash Sharma", "IND", PlayerRole.SPIN_BOWLER, 12, 23, 25, 83, 78, 3.2),
                p("rcb_14", "Devdutt Padikkal", "IND", PlayerRole.BATTER, 37, 26, 83, 20, 82, 4.5)
            )
        ),
        TeamClub(
            id = "mi",
            leagueId = LeagueId.IPL,
            name = "Mumbai Indians",
            shortCode = "MI",
            homeGround = "Wankhede Stadium",
            city = "Mumbai",
            titlesWon = 5,
            jersey = JerseyKit(0xFF004BA0, 0xFF022C66, 0xFFD4AF37, 0xFFFFFFFF, JerseyPattern.GOLD_STRIPES, "SLICE"),
            squad = listOf(
                p("mi_1", "Rohit Sharma", "IND", PlayerRole.BATTER, 45, 39, 93, 30, 84, 16.3),
                p("mi_2", "Ryan Rickelton", "SA", PlayerRole.WICKET_KEEPER, 44, 30, 85, 18, 84, 4.5, overseas = true),
                p("mi_3", "Suryakumar Yadav", "IND", PlayerRole.BATTER, 63, 36, 95, 22, 89, 16.35, cap = true),
                p("mi_4", "Tilak Varma", "IND", PlayerRole.BATTER, 9, 24, 88, 48, 86, 8.0),
                p("mi_5", "Will Jacks", "ENG", PlayerRole.ALL_ROUNDER, 22, 28, 86, 75, 86, 5.25, overseas = true),
                p("mi_6", "Naman Dhir", "IND", PlayerRole.ALL_ROUNDER, 19, 27, 80, 62, 82, 5.25),
                p("mi_7", "Mitchell Santner", "NZ", PlayerRole.SPIN_BOWLER, 74, 34, 71, 86, 88, 5.0, overseas = true),
                p("mi_8", "Arshdeep Singh", "IND", PlayerRole.PACE_BOWLER, 2, 27, 30, 91, 80, 18.0),
                p("mi_9", "Jasprit Bumrah", "IND", PlayerRole.PACE_BOWLER, 93, 33, 32, 98, 84, 18.0),
                p("mi_10", "Matheesha Pathirana", "SL", PlayerRole.PACE_BOWLER, 81, 24, 24, 92, 82, 28.0, overseas = true),
                p("mi_11", "Shardul Thakur", "IND", PlayerRole.ALL_ROUNDER, 54, 35, 62, 84, 82, 4.0),
                p("mi_12", "Vignesh Puthur", "IND", PlayerRole.SPIN_BOWLER, 21, 25, 28, 81, 77, 1.5)
            )
        ),
        TeamClub(
            id = "csk",
            leagueId = LeagueId.IPL,
            name = "Chennai Super Kings",
            shortCode = "CSK",
            homeGround = "MA Chidambaram Stadium",
            city = "Chennai",
            titlesWon = 5,
            jersey = JerseyKit(0xFFFACC15, 0xFFCA8A04, 0xFF1D4ED8, 0xFF0F172A, JerseyPattern.CLASSIC_BAND, "ETIHAD"),
            squad = listOf(
                p("csk_1", "Ruturaj Gaikwad", "IND", PlayerRole.BATTER, 31, 29, 91, 20, 86, 18.0, cap = true),
                p("csk_2", "Sanju Samson", "IND", PlayerRole.WICKET_KEEPER, 11, 32, 89, 15, 88, 16.0),
                p("csk_3", "Dewald Brevis", "SA", PlayerRole.BATTER, 17, 23, 86, 45, 85, 6.5, overseas = true),
                p("csk_4", "Shivam Dube", "IND", PlayerRole.ALL_ROUNDER, 25, 33, 86, 68, 79, 12.0),
                p("csk_5", "Ayush Mhatre", "IND", PlayerRole.BATTER, 56, 19, 82, 28, 84, 0.3),
                p("csk_6", "Jamie Overton", "ENG", PlayerRole.ALL_ROUNDER, 75, 32, 77, 83, 83, 4.2, overseas = true),
                p("csk_7", "Nathan Smith", "NZ", PlayerRole.ALL_ROUNDER, 26, 28, 70, 84, 82, 4.0, overseas = true),
                p("csk_8", "Noor Ahmad", "AFG", PlayerRole.SPIN_BOWLER, 15, 21, 32, 90, 81, 10.0, overseas = true),
                p("csk_9", "Nitish Rana", "IND", PlayerRole.BATTER, 27, 33, 84, 46, 82, 0.5),
                p("csk_10", "Avesh Khan", "IND", PlayerRole.PACE_BOWLER, 6, 30, 30, 85, 78, 7.5),
                p("csk_11", "Tushar Deshpande", "IND", PlayerRole.PACE_BOWLER, 24, 31, 26, 84, 78, 6.0),
                p("csk_12", "Rahul Chahar", "IND", PlayerRole.SPIN_BOWLER, 28, 27, 36, 85, 80, 3.0),
                p("csk_13", "Sarfaraz Khan", "IND", PlayerRole.BATTER, 97, 29, 83, 22, 79, 2.0)
            )
        ),
        TeamClub(
            id = "kkr",
            leagueId = LeagueId.IPL,
            name = "Kolkata Knight Riders",
            shortCode = "KKR",
            homeGround = "Eden Gardens",
            city = "Kolkata",
            titlesWon = 3,
            jersey = JerseyKit(0xFF3B1D73, 0xFF1E0B42, 0xFFEAB308, 0xFFFDE047, JerseyPattern.LIGHTNING_V, "DREAM11"),
            squad = listOf(
                p("kkr_1", "Sunil Narine", "WI", PlayerRole.ALL_ROUNDER, 74, 38, 84, 92, 82, 12.0, overseas = true),
                p("kkr_2", "Finn Allen", "NZ", PlayerRole.WICKET_KEEPER, 16, 27, 86, 15, 84, 5.5, overseas = true),
                p("kkr_3", "Ajinkya Rahane", "IND", PlayerRole.BATTER, 27, 38, 84, 20, 88, 3.0, cap = true),
                p("kkr_4", "Cameron Green", "AUS", PlayerRole.ALL_ROUNDER, 42, 27, 88, 85, 91, 17.5, overseas = true),
                p("kkr_5", "Rinku Singh", "IND", PlayerRole.BATTER, 35, 29, 89, 25, 91, 13.0),
                p("kkr_6", "Ben Stokes", "ENG", PlayerRole.ALL_ROUNDER, 55, 35, 88, 86, 92, 14.0, overseas = true),
                p("kkr_7", "Nehal Wadhera", "IND", PlayerRole.BATTER, 14, 26, 82, 30, 84, 6.0),
                p("kkr_8", "Ramandeep Singh", "IND", PlayerRole.ALL_ROUNDER, 22, 29, 79, 72, 88, 4.0),
                p("kkr_9", "Harshit Rana", "IND", PlayerRole.PACE_BOWLER, 23, 24, 48, 88, 82, 6.0),
                p("kkr_10", "Varun Chakravarthy", "IND", PlayerRole.SPIN_BOWLER, 29, 35, 22, 93, 79, 12.0),
                p("kkr_11", "Vaibhav Arora", "IND", PlayerRole.PACE_BOWLER, 33, 29, 25, 83, 78, 3.5),
                p("kkr_12", "Angkrish Raghuvanshi", "IND", PlayerRole.BATTER, 18, 22, 83, 28, 85, 3.0),
                p("kkr_13", "Dan Lawrence", "ENG", PlayerRole.BATTER, 28, 29, 85, 58, 84, 9.0, overseas = true)
            )
        ),
        TeamClub(
            id = "srh",
            leagueId = LeagueId.IPL,
            name = "Sunrisers Hyderabad",
            shortCode = "SRH",
            homeGround = "Rajiv Gandhi Intl. Stadium",
            city = "Hyderabad",
            titlesWon = 1,
            jersey = JerseyKit(0xFFEA580C, 0xFF111827, 0xFFF97316, 0xFFFFFFFF, JerseyPattern.FLAME_DIAGONAL, "KENT"),
            squad = listOf(
                p("srh_1", "Aniket Verma", "IND", PlayerRole.BATTER, 7, 24, 83, 25, 83, 0.3),
                p("srh_2", "Abhishek Sharma", "IND", PlayerRole.ALL_ROUNDER, 4, 26, 91, 68, 86, 14.0),
                p("srh_3", "Ishan Kishan", "IND", PlayerRole.WICKET_KEEPER, 32, 28, 87, 15, 86, 11.25),
                p("srh_4", "Heinrich Klaasen", "SA", PlayerRole.WICKET_KEEPER, 45, 35, 93, 18, 87, 23.0, overseas = true),
                p("srh_5", "Nitish Kumar Reddy", "IND", PlayerRole.ALL_ROUNDER, 88, 23, 85, 79, 86, 6.0),
                p("srh_6", "Shimron Hetmyer", "WI", PlayerRole.BATTER, 2, 29, 86, 20, 87, 9.5, overseas = true),
                p("srh_7", "Pat Cummins", "AUS", PlayerRole.PACE_BOWLER, 30, 33, 66, 92, 86, 18.0, cap = true, overseas = true),
                p("srh_8", "Harsh Dubey", "IND", PlayerRole.ALL_ROUNDER, 14, 24, 68, 84, 83, 2.0),
                p("srh_9", "Bailapudi Yeswanth", "IND", PlayerRole.SPIN_BOWLER, 19, 21, 35, 85, 81, 15.25),
                p("srh_10", "T Natarajan", "IND", PlayerRole.PACE_BOWLER, 44, 35, 22, 87, 78, 5.0),
                p("srh_11", "Khaleel Ahmed", "IND", PlayerRole.PACE_BOWLER, 71, 29, 28, 86, 79, 4.8)
            )
        ),
        TeamClub(
            id = "rr",
            leagueId = LeagueId.IPL,
            name = "Rajasthan Royals",
            shortCode = "RR",
            homeGround = "Sawai Mansingh Stadium",
            city = "Jaipur",
            titlesWon = 1,
            jersey = JerseyKit(0xFFDB2777, 0xFF1E3A8A, 0xFFF9A8D4, 0xFFFFFFFF, JerseyPattern.ROYAL_SASH, "LUMINOUS"),
            squad = listOf(
                p("rr_1", "Yashasvi Jaiswal", "IND", PlayerRole.BATTER, 64, 24, 93, 32, 88, 18.0),
                p("rr_2", "Vaibhav Sooryavanshi", "IND", PlayerRole.BATTER, 12, 16, 84, 25, 82, 4.0),
                p("rr_3", "Riyan Parag", "IND", PlayerRole.ALL_ROUNDER, 5, 25, 87, 72, 89, 14.0, cap = true),
                p("rr_4", "Dhruv Jurel", "IND", PlayerRole.WICKET_KEEPER, 21, 25, 85, 15, 88, 14.0),
                p("rr_5", "James Coles", "ENG", PlayerRole.ALL_ROUNDER, 24, 22, 81, 80, 84, 7.2, overseas = true),
                p("rr_6", "Dasun Shanaka", "SL", PlayerRole.ALL_ROUNDER, 7, 35, 80, 77, 83, 4.5, overseas = true),
                p("rr_7", "Ravindra Jadeja", "IND", PlayerRole.ALL_ROUNDER, 8, 38, 83, 88, 94, 14.0),
                p("rr_8", "Jofra Archer", "ENG", PlayerRole.PACE_BOWLER, 22, 31, 48, 93, 85, 12.5, overseas = true),
                p("rr_9", "Nahid Rana", "BAN", PlayerRole.PACE_BOWLER, 18, 24, 24, 88, 79, 15.0, overseas = true),
                p("rr_10", "Mohammed Shami", "IND", PlayerRole.PACE_BOWLER, 11, 36, 34, 90, 78, 10.0),
                p("rr_11", "Ravi Bishnoi", "IND", PlayerRole.SPIN_BOWLER, 56, 26, 30, 89, 86, 11.0),
                p("rr_12", "Sandeep Sharma", "IND", PlayerRole.PACE_BOWLER, 66, 33, 28, 86, 80, 4.0)
            )
        ),
        TeamClub(
            id = "dc",
            leagueId = LeagueId.IPL,
            name = "Delhi Capitals",
            shortCode = "DC",
            homeGround = "Arun Jaitley Stadium",
            city = "New Delhi",
            titlesWon = 0,
            jersey = JerseyKit(0xFF1D4ED8, 0xFFDC2626, 0xFF60A5FA, 0xFFFFFFFF, JerseyPattern.TIGER_SLASH, "JSW"),
            squad = listOf(
                p("dc_1", "KL Rahul", "IND", PlayerRole.WICKET_KEEPER, 1, 34, 91, 15, 88, 14.0, cap = true),
                p("dc_2", "Prithvi Shaw", "IND", PlayerRole.BATTER, 100, 27, 84, 22, 80, 3.0),
                p("dc_3", "Tristan Stubbs", "SA", PlayerRole.BATTER, 30, 26, 88, 42, 90, 10.0, overseas = true),
                p("dc_4", "Axar Patel", "IND", PlayerRole.ALL_ROUNDER, 20, 32, 83, 89, 89, 16.5),
                p("dc_5", "Ashutosh Sharma", "IND", PlayerRole.BATTER, 29, 28, 83, 25, 83, 3.8),
                p("dc_6", "David Miller", "SA", PlayerRole.BATTER, 10, 37, 90, 20, 91, 7.5, overseas = true),
                p("dc_7", "Rishabh Pant", "IND", PlayerRole.WICKET_KEEPER, 17, 29, 92, 15, 89, 27.0),
                p("dc_8", "Sonny Baker", "ENG", PlayerRole.PACE_BOWLER, 91, 23, 30, 89, 83, 24.0, overseas = true),
                p("dc_9", "Lungi Ngidi", "SA", PlayerRole.PACE_BOWLER, 22, 30, 28, 88, 81, 6.0, overseas = true),
                p("dc_10", "Vipraj Nigam", "IND", PlayerRole.ALL_ROUNDER, 28, 22, 68, 84, 83, 4.0),
                p("dc_11", "Mukesh Kumar", "IND", PlayerRole.PACE_BOWLER, 49, 33, 24, 84, 79, 8.0)
            )
        ),
        TeamClub(
            id = "pbks",
            leagueId = LeagueId.IPL,
            name = "Punjab Kings",
            shortCode = "PBKS",
            homeGround = "Maharaja Yadavindra Stadium",
            city = "Mullanpur",
            titlesWon = 0,
            jersey = JerseyKit(0xFFDC2626, 0xFF7F1D1D, 0xFFFDE047, 0xFFFDE047, JerseyPattern.FLAME_DIAGONAL, "BKT"),
            squad = listOf(
                p("pbks_1", "Prabhsimran Singh", "IND", PlayerRole.WICKET_KEEPER, 84, 26, 85, 15, 84, 4.0),
                p("pbks_2", "Priyansh Arya", "IND", PlayerRole.BATTER, 18, 25, 84, 22, 83, 3.8),
                p("pbks_3", "Shreyas Iyer", "IND", PlayerRole.BATTER, 96, 32, 92, 24, 89, 26.75, cap = true),
                p("pbks_4", "Marcus Stoinis", "AUS", PlayerRole.ALL_ROUNDER, 17, 37, 86, 80, 86, 11.0, overseas = true),
                p("pbks_5", "Shashank Singh", "IND", PlayerRole.BATTER, 19, 35, 85, 32, 85, 5.5),
                p("pbks_6", "Hardik Pandya", "IND", PlayerRole.ALL_ROUNDER, 33, 33, 87, 85, 90, 16.35),
                p("pbks_7", "Azmatullah Omarzai", "AFG", PlayerRole.ALL_ROUNDER, 9, 26, 80, 84, 84, 4.5, overseas = true),
                p("pbks_8", "Trent Boult", "NZ", PlayerRole.PACE_BOWLER, 18, 37, 34, 92, 84, 5.2, overseas = true),
                p("pbks_9", "Yuzvendra Chahal", "IND", PlayerRole.SPIN_BOWLER, 3, 36, 20, 91, 78, 18.0),
                p("pbks_10", "Akash Deep", "IND", PlayerRole.PACE_BOWLER, 41, 30, 36, 86, 80, 8.0),
                p("pbks_11", "Harpreet Brar", "IND", PlayerRole.SPIN_BOWLER, 95, 31, 52, 83, 82, 3.0),
                p("pbks_12", "Xavier Bartlett", "AUS", PlayerRole.PACE_BOWLER, 19, 28, 38, 88, 81, 6.0, overseas = true)
            )
        ),
        TeamClub(
            id = "gt",
            leagueId = LeagueId.IPL,
            name = "Gujarat Titans",
            shortCode = "GT",
            homeGround = "Narendra Modi Stadium",
            city = "Ahmedabad",
            titlesWon = 1,
            jersey = JerseyKit(0xFF0F172A, 0xFF1E293B, 0xFFD4AF37, 0xFFF5C451, JerseyPattern.STAR_PANEL, "DREAM11"),
            squad = listOf(
                p("gt_1", "Shubman Gill", "IND", PlayerRole.BATTER, 77, 27, 94, 22, 88, 16.5, cap = true),
                p("gt_2", "Sai Sudharsan", "IND", PlayerRole.BATTER, 23, 25, 89, 25, 85, 8.5),
                p("gt_3", "Jos Buttler", "ENG", PlayerRole.WICKET_KEEPER, 63, 36, 93, 15, 89, 15.75, overseas = true),
                p("gt_4", "Sherfane Rutherford", "WI", PlayerRole.BATTER, 50, 28, 84, 42, 84, 4.5, overseas = true),
                p("gt_5", "Harshal Patel", "IND", PlayerRole.PACE_BOWLER, 23, 36, 52, 86, 80, 8.0),
                p("gt_6", "Rahul Tewatia", "IND", PlayerRole.ALL_ROUNDER, 9, 33, 82, 72, 83, 4.0),
                p("gt_7", "Rashid Khan", "AFG", PlayerRole.SPIN_BOWLER, 19, 28, 72, 96, 90, 18.0, overseas = true),
                p("gt_8", "Washington Sundar", "IND", PlayerRole.ALL_ROUNDER, 5, 27, 76, 85, 84, 3.2),
                p("gt_9", "Kagiso Rabada", "SA", PlayerRole.PACE_BOWLER, 25, 31, 40, 92, 83, 10.75, overseas = true),
                p("gt_10", "Mohammed Siraj", "IND", PlayerRole.PACE_BOWLER, 73, 32, 30, 90, 83, 12.25),
                p("gt_11", "Prasidh Krishna", "IND", PlayerRole.PACE_BOWLER, 24, 30, 24, 87, 79, 9.5),
                p("gt_12", "Jason Holder", "WI", PlayerRole.ALL_ROUNDER, 98, 35, 74, 85, 84, 5.0, overseas = true)
            )
        ),
        TeamClub(
            id = "lsg",
            leagueId = LeagueId.IPL,
            name = "Lucknow Super Giants",
            shortCode = "LSG",
            homeGround = "Ekana Cricket Stadium",
            city = "Lucknow",
            titlesWon = 0,
            jersey = JerseyKit(0xFF0E7490, 0xFF172554, 0xFFF97316, 0xFFFFFFFF, JerseyPattern.CLASSIC_BAND, "MY11CIRCLE"),
            squad = listOf(
                p("lsg_1", "Sam Curran", "ENG", PlayerRole.ALL_ROUNDER, 58, 28, 81, 87, 86, 9.5, overseas = true),
                p("lsg_2", "Aiden Markram", "SA", PlayerRole.BATTER, 4, 32, 88, 66, 90, 5.0, overseas = true),
                p("lsg_3", "Himmat Singh", "IND", PlayerRole.BATTER, 14, 30, 81, 30, 82, 3.0),
                p("lsg_4", "Nicholas Pooran", "WI", PlayerRole.WICKET_KEEPER, 29, 31, 93, 15, 87, 21.0, cap = true, overseas = true),
                p("lsg_5", "Siddharth Joon", "IND", PlayerRole.BATTER, 22, 22, 84, 25, 83, 19.75),
                p("lsg_6", "Ayush Badoni", "IND", PlayerRole.BATTER, 3, 27, 82, 48, 85, 4.0),
                p("lsg_7", "Abdul Samad", "IND", PlayerRole.ALL_ROUNDER, 1, 25, 82, 52, 85, 4.2),
                p("lsg_8", "Deepak Chahar", "IND", PlayerRole.PACE_BOWLER, 90, 34, 54, 86, 80, 4.0),
                p("lsg_9", "Kuldeep Yadav", "IND", PlayerRole.SPIN_BOWLER, 23, 32, 35, 93, 81, 13.25),
                p("lsg_10", "Spencer Johnson", "AUS", PlayerRole.PACE_BOWLER, 44, 31, 26, 88, 80, 7.5, overseas = true),
                p("lsg_11", "Mayank Yadav", "IND", PlayerRole.PACE_BOWLER, 81, 24, 22, 91, 80, 11.0),
                p("lsg_12", "Shahbaz Ahmed", "IND", PlayerRole.ALL_ROUNDER, 21, 32, 72, 82, 85, 2.4)
            )
        ),

        // ==================== KFC BIG BASH LEAGUE (BBL 16) ====================
        TeamClub(
            id = "bbl_six",
            leagueId = LeagueId.BBL,
            name = "Sydney Sixers",
            shortCode = "SIX",
            homeGround = "Sydney Cricket Ground",
            city = "Sydney",
            titlesWon = 3,
            jersey = JerseyKit(0xFFEC4899, 0xFF1F2937, 0xFFFFFFFF, 0xFFFFFFFF, JerseyPattern.LIGHTNING_V, "KFC"),
            squad = listOf(
                p("six_1", "Steve Smith", "AUS", PlayerRole.BATTER, 49, 37, 94, 42, 91, 14.0, cap = true),
                p("six_2", "Josh Philippe", "AUS", PlayerRole.WICKET_KEEPER, 22, 29, 85, 15, 86, 7.0),
                p("six_3", "Tim Seifert", "NZ", PlayerRole.WICKET_KEEPER, 43, 32, 85, 15, 85, 7.5, overseas = true),
                p("six_4", "Jordan Silk", "AUS", PlayerRole.BATTER, 14, 34, 83, 20, 93, 6.0),
                p("six_5", "Jack Edwards", "AUS", PlayerRole.ALL_ROUNDER, 18, 26, 82, 80, 85, 6.5),
                p("six_6", "Sean Abbott", "AUS", PlayerRole.PACE_BOWLER, 77, 34, 65, 88, 88, 9.0),
                p("six_7", "Ben Dwarshuis", "AUS", PlayerRole.PACE_BOWLER, 27, 32, 54, 87, 84, 7.5),
                p("six_8", "Chris Jordan", "ENG", PlayerRole.PACE_BOWLER, 34, 38, 56, 86, 92, 8.0, overseas = true)
            )
        ),
        TeamClub(
            id = "bbl_sco",
            leagueId = LeagueId.BBL,
            name = "Perth Scorchers",
            shortCode = "SCO",
            homeGround = "Optus Stadium",
            city = "Perth",
            titlesWon = 5,
            jersey = JerseyKit(0xFFF97316, 0xFF111827, 0xFFFDBA74, 0xFFFFFFFF, JerseyPattern.FLAME_DIAGONAL, "KFC"),
            squad = listOf(
                p("sco_1", "Mitchell Marsh", "AUS", PlayerRole.ALL_ROUNDER, 8, 35, 90, 78, 86, 13.0, cap = true),
                p("sco_2", "Zak Crawley", "ENG", PlayerRole.BATTER, 6, 28, 86, 20, 85, 8.5, overseas = true),
                p("sco_3", "Cooper Connolly", "AUS", PlayerRole.ALL_ROUNDER, 31, 23, 84, 79, 86, 6.5),
                p("sco_4", "Aaron Hardie", "AUS", PlayerRole.ALL_ROUNDER, 20, 27, 85, 82, 85, 8.0),
                p("sco_5", "Ashton Turner", "AUS", PlayerRole.BATTER, 17, 33, 84, 48, 87, 7.0),
                p("sco_6", "Ashton Agar", "AUS", PlayerRole.SPIN_BOWLER, 18, 33, 66, 86, 88, 8.0),
                p("sco_7", "Jhye Richardson", "AUS", PlayerRole.PACE_BOWLER, 60, 30, 42, 90, 84, 9.5),
                p("sco_8", "Lance Morris", "AUS", PlayerRole.PACE_BOWLER, 28, 28, 28, 89, 81, 8.5)
            )
        ),
        TeamClub(
            id = "bbl_sta",
            leagueId = LeagueId.BBL,
            name = "Melbourne Stars",
            shortCode = "STA",
            homeGround = "Melbourne Cricket Ground",
            city = "Melbourne",
            titlesWon = 0,
            jersey = JerseyKit(0xFF16A34A, 0xFF052E16, 0xFF4ADE80, 0xFFFFFFFF, JerseyPattern.STAR_PANEL, "KFC"),
            squad = listOf(
                p("sta_1", "Finn Allen", "NZ", PlayerRole.WICKET_KEEPER, 16, 27, 87, 15, 84, 8.0, overseas = true),
                p("sta_2", "Glenn Maxwell", "AUS", PlayerRole.ALL_ROUNDER, 32, 38, 91, 82, 93, 14.0),
                p("sta_3", "Marcus Stoinis", "AUS", PlayerRole.ALL_ROUNDER, 17, 37, 88, 81, 87, 12.0, cap = true),
                p("sta_4", "Hilton Cartwright", "AUS", PlayerRole.BATTER, 35, 34, 82, 40, 85, 6.0),
                p("sta_5", "Jamie Overton", "ENG", PlayerRole.ALL_ROUNDER, 75, 32, 78, 84, 83, 7.5, overseas = true),
                p("sta_6", "Sam Harper", "AUS", PlayerRole.WICKET_KEEPER, 13, 30, 81, 15, 85, 5.5),
                p("sta_7", "Todd Murphy", "AUS", PlayerRole.SPIN_BOWLER, 36, 26, 36, 86, 81, 7.0),
                p("sta_8", "Peter Siddle", "AUS", PlayerRole.PACE_BOWLER, 64, 42, 34, 85, 80, 6.5)
            )
        ),
        TeamClub(
            id = "bbl_hur",
            leagueId = LeagueId.BBL,
            name = "Hobart Hurricanes",
            shortCode = "HUR",
            homeGround = "Blundstone Arena",
            city = "Hobart",
            titlesWon = 1,
            jersey = JerseyKit(0xFF7C3AED, 0xFF2E1065, 0xFFC4B5FD, 0xFFFFFFFF, JerseyPattern.ROYAL_CHEVRON, "KFC"),
            squad = listOf(
                p("hur_1", "Shai Hope", "WI", PlayerRole.WICKET_KEEPER, 4, 33, 88, 15, 87, 9.0, overseas = true),
                p("hur_2", "Ben McDermott", "AUS", PlayerRole.WICKET_KEEPER, 28, 32, 86, 15, 85, 8.0),
                p("hur_3", "Tim David", "AUS", PlayerRole.BATTER, 8, 30, 88, 50, 88, 10.0),
                p("hur_4", "Nikhil Chaudhary", "AUS", PlayerRole.ALL_ROUNDER, 7, 30, 83, 78, 85, 6.5),
                p("hur_5", "Beau Webster", "AUS", PlayerRole.ALL_ROUNDER, 20, 33, 83, 82, 86, 7.5),
                p("hur_6", "Nathan Ellis", "AUS", PlayerRole.PACE_BOWLER, 12, 32, 36, 90, 84, 10.5, cap = true),
                p("hur_7", "Adam Zampa", "AUS", PlayerRole.SPIN_BOWLER, 88, 34, 30, 92, 83, 12.0),
                p("hur_8", "Riley Meredith", "AUS", PlayerRole.PACE_BOWLER, 16, 30, 24, 87, 80, 8.0)
            )
        ),

        // ==================== BETWAY SA20 2026-27 ====================
        TeamClub(
            id = "sa_mict",
            leagueId = LeagueId.SA20,
            name = "MI Cape Town",
            shortCode = "MICT",
            homeGround = "Newlands Cricket Ground",
            city = "Cape Town",
            titlesWon = 1,
            jersey = JerseyKit(0xFF0284C7, 0xFF0C4A6E, 0xFFFACC15, 0xFFFFFFFF, JerseyPattern.GOLD_STRIPES, "BETWAY"),
            squad = listOf(
                p("mict_1", "Ryan Rickelton", "SA", PlayerRole.WICKET_KEEPER, 44, 30, 87, 15, 86, 8.5),
                p("mict_2", "Will Jacks", "ENG", PlayerRole.ALL_ROUNDER, 22, 28, 88, 76, 87, 10.0, overseas = true),
                p("mict_3", "Nicholas Pooran", "WI", PlayerRole.WICKET_KEEPER, 29, 31, 93, 15, 87, 15.0, overseas = true),
                p("mict_4", "Reeza Hendricks", "SA", PlayerRole.BATTER, 17, 37, 85, 25, 84, 7.0),
                p("mict_5", "George Linde", "SA", PlayerRole.ALL_ROUNDER, 27, 35, 78, 84, 84, 7.0),
                p("mict_6", "Rashid Khan", "AFG", PlayerRole.SPIN_BOWLER, 19, 28, 72, 96, 90, 16.0, cap = true, overseas = true),
                p("mict_7", "Kagiso Rabada", "SA", PlayerRole.PACE_BOWLER, 25, 31, 40, 93, 83, 13.5),
                p("mict_8", "Trent Boult", "NZ", PlayerRole.PACE_BOWLER, 18, 37, 34, 92, 84, 12.0, overseas = true)
            )
        ),
        TeamClub(
            id = "sa_dsg",
            leagueId = LeagueId.SA20,
            name = "Durban's Super Giants",
            shortCode = "DSG",
            homeGround = "Kingsmead Cricket Ground",
            city = "Durban",
            titlesWon = 0,
            jersey = JerseyKit(0xFF0369A1, 0xFF0F172A, 0xFF38BDF8, 0xFFFFFFFF, JerseyPattern.CLASSIC_BAND, "BETWAY"),
            squad = listOf(
                p("dsg_1", "Jos Buttler", "ENG", PlayerRole.WICKET_KEEPER, 63, 36, 93, 15, 89, 14.0, overseas = true),
                p("dsg_2", "Devon Conway", "NZ", PlayerRole.WICKET_KEEPER, 88, 35, 88, 15, 86, 9.5, overseas = true),
                p("dsg_3", "Aiden Markram", "SA", PlayerRole.BATTER, 4, 32, 89, 68, 90, 11.5, cap = true),
                p("dsg_4", "Kane Williamson", "NZ", PlayerRole.BATTER, 22, 36, 90, 35, 88, 11.0, overseas = true),
                p("dsg_5", "Heinrich Klaasen", "SA", PlayerRole.WICKET_KEEPER, 45, 35, 93, 18, 87, 15.5),
                p("dsg_6", "Sunil Narine", "WI", PlayerRole.ALL_ROUNDER, 74, 38, 83, 92, 82, 12.0, overseas = true),
                p("dsg_7", "Noor Ahmad", "AFG", PlayerRole.SPIN_BOWLER, 15, 21, 32, 90, 81, 10.0, overseas = true),
                p("dsg_8", "Gerald Coetzee", "SA", PlayerRole.PACE_BOWLER, 62, 26, 45, 88, 82, 9.0)
            )
        ),
        TeamClub(
            id = "sa_jsk",
            leagueId = LeagueId.SA20,
            name = "Joburg Super Kings",
            shortCode = "JSK",
            homeGround = "DP World Wanderers Stadium",
            city = "Johannesburg",
            titlesWon = 0,
            jersey = JerseyKit(0xFFEAB308, 0xFFA16207, 0xFF1E3A8A, 0xFF0F172A, JerseyPattern.GOLD_STRIPES, "BETWAY"),
            squad = listOf(
                p("jsk_1", "Faf du Plessis", "SA", PlayerRole.BATTER, 18, 42, 87, 20, 91, 10.0, cap = true),
                p("jsk_2", "James Vince", "ENG", PlayerRole.BATTER, 14, 35, 86, 20, 86, 8.5, overseas = true),
                p("jsk_3", "Rilee Rossouw", "SA", PlayerRole.BATTER, 32, 37, 86, 20, 84, 8.0),
                p("jsk_4", "Donovan Ferreira", "SA", PlayerRole.ALL_ROUNDER, 11, 28, 84, 70, 87, 7.5),
                p("jsk_5", "Wiaan Mulder", "SA", PlayerRole.ALL_ROUNDER, 13, 28, 85, 84, 85, 9.5),
                p("jsk_6", "Akeal Hosein", "WI", PlayerRole.SPIN_BOWLER, 21, 33, 56, 88, 84, 8.5, overseas = true),
                p("jsk_7", "Nandre Burger", "SA", PlayerRole.PACE_BOWLER, 71, 31, 28, 88, 81, 9.0),
                p("jsk_8", "Reece Topley", "ENG", PlayerRole.PACE_BOWLER, 38, 32, 26, 87, 79, 8.5, overseas = true)
            )
        ),
        TeamClub(
            id = "sa_pr",
            leagueId = LeagueId.SA20,
            name = "Paarl Royals",
            shortCode = "PR",
            homeGround = "Boland Park",
            city = "Paarl",
            titlesWon = 0,
            jersey = JerseyKit(0xFFEC4899, 0xFF831843, 0xFFFBCFE8, 0xFFFFFFFF, JerseyPattern.ROYAL_SASH, "BETWAY"),
            squad = listOf(
                p("pr_1", "Lhuan-dre Pretorius", "SA", PlayerRole.WICKET_KEEPER, 12, 20, 85, 15, 84, 6.5),
                p("pr_2", "Dan Lawrence", "ENG", PlayerRole.BATTER, 28, 29, 85, 58, 84, 8.0, overseas = true),
                p("pr_3", "David Miller", "SA", PlayerRole.BATTER, 10, 37, 91, 20, 92, 13.0, cap = true),
                p("pr_4", "Sikandar Raza", "ZIM", PlayerRole.ALL_ROUNDER, 24, 40, 85, 85, 86, 9.5, overseas = true),
                p("pr_5", "Gudakesh Motie", "WI", PlayerRole.SPIN_BOWLER, 64, 31, 52, 87, 81, 7.5, overseas = true),
                p("pr_6", "Mujeeb Ur Rahman", "AFG", PlayerRole.SPIN_BOWLER, 88, 25, 38, 88, 80, 8.5, overseas = true),
                p("pr_7", "Bjorn Fortuin", "SA", PlayerRole.SPIN_BOWLER, 16, 32, 42, 85, 82, 7.0),
                p("pr_8", "Ottneil Baartman", "SA", PlayerRole.PACE_BOWLER, 9, 33, 24, 88, 79, 8.0)
            )
        ),

        // ==================== ICC WORLD CUP CHAMPIONSHIP ====================
        TeamClub(
            id = "icc_ind",
            leagueId = LeagueId.ICC,
            name = "India",
            shortCode = "IND",
            homeGround = "Narendra Modi Stadium",
            city = "Ahmedabad",
            titlesWon = 4,
            jersey = JerseyKit(0xFF1D4ED8, 0xFF0C2D6B, 0xFFF97316, 0xFFFFFFFF, JerseyPattern.TIGER_SLASH, "INDIA"),
            squad = listOf(
                p("ind_1", "Rohit Sharma", "IND", PlayerRole.BATTER, 45, 39, 94, 30, 85, 18.0),
                p("ind_2", "Shubman Gill", "IND", PlayerRole.BATTER, 77, 27, 94, 22, 88, 17.0, cap = true),
                p("ind_3", "Virat Kohli", "IND", PlayerRole.BATTER, 18, 38, 96, 35, 92, 20.0),
                p("ind_4", "Suryakumar Yadav", "IND", PlayerRole.BATTER, 63, 36, 95, 22, 89, 17.0),
                p("ind_5", "Shreyas Iyer", "IND", PlayerRole.BATTER, 96, 32, 92, 24, 89, 16.0),
                p("ind_6", "Rishabh Pant", "IND", PlayerRole.WICKET_KEEPER, 17, 29, 92, 15, 89, 16.5),
                p("ind_7", "Hardik Pandya", "IND", PlayerRole.ALL_ROUNDER, 33, 33, 88, 86, 90, 17.0),
                p("ind_8", "Axar Patel", "IND", PlayerRole.ALL_ROUNDER, 20, 32, 84, 90, 89, 15.0),
                p("ind_9", "Kuldeep Yadav", "IND", PlayerRole.SPIN_BOWLER, 23, 32, 35, 93, 81, 14.0),
                p("ind_10", "Arshdeep Singh", "IND", PlayerRole.PACE_BOWLER, 2, 27, 30, 91, 80, 15.0),
                p("ind_11", "Jasprit Bumrah", "IND", PlayerRole.PACE_BOWLER, 93, 33, 32, 98, 84, 20.0)
            )
        ),
        TeamClub(
            id = "icc_aus",
            leagueId = LeagueId.ICC,
            name = "Australia",
            shortCode = "AUS",
            homeGround = "Melbourne Cricket Ground",
            city = "Melbourne",
            titlesWon = 7,
            jersey = JerseyKit(0xFFEAB308, 0xFF14532D, 0xFF15803D, 0xFF0F172A, JerseyPattern.CLASSIC_BAND, "AUSTRALIA"),
            squad = listOf(
                p("aus_1", "Travis Head", "AUS", PlayerRole.BATTER, 62, 32, 95, 48, 87, 17.0),
                p("aus_2", "Mitchell Marsh", "AUS", PlayerRole.ALL_ROUNDER, 8, 35, 90, 78, 86, 15.0, cap = true),
                p("aus_3", "Steve Smith", "AUS", PlayerRole.BATTER, 49, 37, 94, 42, 91, 16.0),
                p("aus_4", "Glenn Maxwell", "AUS", PlayerRole.ALL_ROUNDER, 32, 38, 90, 82, 93, 15.0),
                p("aus_5", "Josh Inglis", "AUS", PlayerRole.WICKET_KEEPER, 48, 31, 88, 15, 88, 11.0),
                p("aus_6", "Tim David", "AUS", PlayerRole.BATTER, 8, 30, 87, 50, 88, 10.5),
                p("aus_7", "Pat Cummins", "AUS", PlayerRole.PACE_BOWLER, 30, 33, 66, 94, 86, 18.0),
                p("aus_8", "Mitchell Starc", "AUS", PlayerRole.PACE_BOWLER, 56, 36, 45, 93, 82, 16.0),
                p("aus_9", "Josh Hazlewood", "AUS", PlayerRole.PACE_BOWLER, 38, 35, 30, 94, 82, 16.0),
                p("aus_10", "Adam Zampa", "AUS", PlayerRole.SPIN_BOWLER, 88, 34, 30, 92, 83, 14.0),
                p("aus_11", "Nathan Ellis", "AUS", PlayerRole.PACE_BOWLER, 12, 32, 36, 89, 84, 11.0)
            )
        ),
        TeamClub(
            id = "icc_eng",
            leagueId = LeagueId.ICC,
            name = "England",
            shortCode = "ENG",
            homeGround = "Lord's Cricket Ground",
            city = "London",
            titlesWon = 3,
            jersey = JerseyKit(0xFFDC2626, 0xFF1E3A8A, 0xFF93C5FD, 0xFFFFFFFF, JerseyPattern.ROYAL_CHEVRON, "ENGLAND"),
            squad = listOf(
                p("eng_1", "Phil Salt", "ENG", PlayerRole.WICKET_KEEPER, 28, 30, 90, 15, 86, 14.0),
                p("eng_2", "Jos Buttler", "ENG", PlayerRole.WICKET_KEEPER, 63, 36, 93, 15, 89, 17.0),
                p("eng_3", "Harry Brook", "ENG", PlayerRole.BATTER, 88, 27, 94, 32, 90, 18.0, cap = true),
                p("eng_4", "Joe Root", "ENG", PlayerRole.BATTER, 66, 35, 94, 68, 89, 17.0),
                p("eng_5", "Jacob Bethell", "ENG", PlayerRole.ALL_ROUNDER, 82, 23, 87, 78, 88, 11.0),
                p("eng_6", "Ben Stokes", "ENG", PlayerRole.ALL_ROUNDER, 55, 35, 89, 87, 92, 17.0),
                p("eng_7", "Sam Curran", "ENG", PlayerRole.ALL_ROUNDER, 58, 28, 81, 88, 86, 13.0),
                p("eng_8", "Jofra Archer", "ENG", PlayerRole.PACE_BOWLER, 22, 31, 48, 94, 85, 16.0),
                p("eng_9", "Adil Rashid", "ENG", PlayerRole.SPIN_BOWLER, 95, 38, 45, 92, 82, 13.0),
                p("eng_10", "Gus Atkinson", "ENG", PlayerRole.PACE_BOWLER, 37, 28, 52, 89, 82, 12.0),
                p("eng_11", "Sonny Baker", "ENG", PlayerRole.PACE_BOWLER, 91, 23, 30, 88, 83, 12.0)
            )
        ),
        TeamClub(
            id = "icc_sa",
            leagueId = LeagueId.ICC,
            name = "South Africa",
            shortCode = "SA",
            homeGround = "SuperSport Park",
            city = "Centurion",
            titlesWon = 1,
            jersey = JerseyKit(0xFF15803D, 0xFF052E16, 0xFFFACC15, 0xFFFDE047, JerseyPattern.LIGHTNING_V, "PROTEAS"),
            squad = listOf(
                p("sa_1", "Ryan Rickelton", "SA", PlayerRole.WICKET_KEEPER, 44, 30, 87, 15, 86, 11.0),
                p("sa_2", "Aiden Markram", "SA", PlayerRole.BATTER, 4, 32, 90, 68, 90, 15.0, cap = true),
                p("sa_3", "Tristan Stubbs", "SA", PlayerRole.BATTER, 30, 26, 89, 42, 90, 13.0),
                p("sa_4", "Heinrich Klaasen", "SA", PlayerRole.WICKET_KEEPER, 45, 35, 94, 18, 87, 17.0),
                p("sa_5", "David Miller", "SA", PlayerRole.BATTER, 10, 37, 91, 20, 92, 15.0),
                p("sa_6", "Dewald Brevis", "SA", PlayerRole.BATTER, 17, 23, 87, 45, 85, 11.0),
                p("sa_7", "Wiaan Mulder", "SA", PlayerRole.ALL_ROUNDER, 13, 28, 86, 85, 85, 13.0),
                p("sa_8", "Marco Jansen", "SA", PlayerRole.ALL_ROUNDER, 70, 26, 75, 90, 85, 14.0),
                p("sa_9", "Keshav Maharaj", "SA", PlayerRole.SPIN_BOWLER, 16, 36, 52, 90, 82, 12.0),
                p("sa_10", "Kagiso Rabada", "SA", PlayerRole.PACE_BOWLER, 25, 31, 40, 94, 83, 17.0),
                p("sa_11", "Anrich Nortje", "SA", PlayerRole.PACE_BOWLER, 20, 33, 28, 91, 81, 14.0)
            )
        ),
        TeamClub(
            id = "icc_nz",
            leagueId = LeagueId.ICC,
            name = "New Zealand",
            shortCode = "NZ",
            homeGround = "Eden Park",
            city = "Auckland",
            titlesWon = 1,
            jersey = JerseyKit(0xFF111827, 0xFF030712, 0xFF2DD4BF, 0xFFFFFFFF, JerseyPattern.STAR_PANEL, "BLACKCAPS"),
            squad = listOf(
                p("nz_1", "Finn Allen", "NZ", PlayerRole.WICKET_KEEPER, 16, 27, 87, 15, 84, 10.5),
                p("nz_2", "Devon Conway", "NZ", PlayerRole.WICKET_KEEPER, 88, 35, 89, 15, 86, 12.0),
                p("nz_3", "Kane Williamson", "NZ", PlayerRole.BATTER, 22, 36, 93, 35, 89, 16.0),
                p("nz_4", "Rachin Ravindra", "NZ", PlayerRole.ALL_ROUNDER, 8, 27, 90, 78, 88, 14.5),
                p("nz_5", "Daryl Mitchell", "NZ", PlayerRole.ALL_ROUNDER, 75, 35, 89, 72, 87, 13.0),
                p("nz_6", "Glenn Phillips", "NZ", PlayerRole.ALL_ROUNDER, 23, 30, 87, 76, 95, 13.0),
                p("nz_7", "Mitchell Santner", "NZ", PlayerRole.SPIN_BOWLER, 74, 34, 72, 90, 89, 13.0, cap = true),
                p("nz_8", "Kyle Jamieson", "NZ", PlayerRole.PACE_BOWLER, 12, 31, 56, 89, 82, 11.5),
                p("nz_9", "Lockie Ferguson", "NZ", PlayerRole.PACE_BOWLER, 69, 35, 30, 91, 83, 13.0),
                p("nz_10", "Trent Boult", "NZ", PlayerRole.PACE_BOWLER, 18, 37, 34, 92, 84, 14.0),
                p("nz_11", "Ish Sodhi", "NZ", PlayerRole.SPIN_BOWLER, 61, 34, 36, 86, 81, 9.5)
            )
        ),
        TeamClub(
            id = "icc_sl",
            leagueId = LeagueId.ICC,
            name = "Sri Lanka",
            shortCode = "SL",
            homeGround = "R. Premadasa Stadium",
            city = "Colombo",
            titlesWon = 2,
            jersey = JerseyKit(0xFF1E3A8A, 0xFF172554, 0xFFFACC15, 0xFFFDE047, JerseyPattern.GOLD_STRIPES, "LIONS"),
            squad = listOf(
                p("sl_1", "Pathum Nissanka", "SL", PlayerRole.BATTER, 18, 28, 90, 20, 87, 12.0),
                p("sl_2", "Kusal Mendis", "SL", PlayerRole.WICKET_KEEPER, 13, 31, 87, 15, 86, 11.0),
                p("sl_3", "Charith Asalanka", "SL", PlayerRole.BATTER, 72, 29, 88, 60, 86, 12.5, cap = true),
                p("sl_4", "Kamindu Mendis", "SL", PlayerRole.ALL_ROUNDER, 21, 28, 88, 76, 86, 12.0),
                p("sl_5", "Dasun Shanaka", "SL", PlayerRole.ALL_ROUNDER, 7, 35, 82, 78, 84, 9.5),
                p("sl_6", "Wanindu Hasaranga", "SL", PlayerRole.SPIN_BOWLER, 49, 29, 68, 92, 87, 14.0),
                p("sl_7", "Maheesh Theekshana", "SL", PlayerRole.SPIN_BOWLER, 61, 26, 26, 88, 79, 10.5),
                p("sl_8", "Matheesha Pathirana", "SL", PlayerRole.PACE_BOWLER, 81, 24, 24, 93, 82, 16.0),
                p("sl_9", "Dushmantha Chameera", "SL", PlayerRole.PACE_BOWLER, 5, 34, 28, 87, 81, 9.5),
                p("sl_10", "Nuwan Thushara", "SL", PlayerRole.PACE_BOWLER, 53, 32, 24, 86, 80, 9.0),
                p("sl_11", "Dunith Wellalage", "SL", PlayerRole.ALL_ROUNDER, 1, 23, 72, 85, 84, 9.5)
            )
        ),



        TeamClub(
            id = "icc_pak",
            leagueId = LeagueId.ICC,
            name = "Pakistan",
            shortCode = "PAK",
            homeGround = "Gaddafi Stadium",
            city = "Lahore",
            titlesWon = 3,
            jersey = JerseyKit(0xFF166534, 0xFF052E16, 0xFF4ADE80, 0xFFFFFFFF, JerseyPattern.STAR_PANEL, "PAKISTAN"),
            squad = listOf(
                p("pak_1", "Saim Ayub", "PAK", PlayerRole.ALL_ROUNDER, 63, 24, 88, 70, 84, 12.0),
                p("pak_2", "Sahibzada Farhan", "PAK", PlayerRole.BATTER, 41, 30, 84, 18, 82, 8.5),
                p("pak_3", "Babar Azam", "PAK", PlayerRole.BATTER, 56, 32, 92, 20, 86, 16.0),
                p("pak_4", "Fakhar Zaman", "PAK", PlayerRole.BATTER, 39, 36, 87, 25, 84, 11.0),
                p("pak_5", "Salman Ali Agha", "PAK", PlayerRole.ALL_ROUNDER, 67, 33, 86, 76, 85, 11.0, cap = true),
                p("pak_6", "Usman Khan", "PAK", PlayerRole.WICKET_KEEPER, 78, 31, 83, 15, 84, 8.0),
                p("pak_7", "Shadab Khan", "PAK", PlayerRole.ALL_ROUNDER, 7, 28, 77, 86, 88, 12.0),
                p("pak_8", "Faheem Ashraf", "PAK", PlayerRole.ALL_ROUNDER, 41, 32, 74, 82, 82, 8.0),
                p("pak_9", "Shaheen Afridi", "PAK", PlayerRole.PACE_BOWLER, 10, 26, 42, 93, 82, 16.5),
                p("pak_10", "Naseem Shah", "PAK", PlayerRole.PACE_BOWLER, 71, 23, 38, 90, 81, 13.0),
                p("pak_11", "Abrar Ahmed", "PAK", PlayerRole.SPIN_BOWLER, 40, 28, 26, 90, 79, 10.5),
                p("pak_12", "Haris Rauf", "PAK", PlayerRole.PACE_BOWLER, 97, 33, 26, 91, 80, 12.5)
            )
        ),
        TeamClub(
            id = "icc_wi",
            leagueId = LeagueId.ICC,
            name = "West Indies",
            shortCode = "WI",
            homeGround = "Kensington Oval",
            city = "Bridgetown",
            titlesWon = 4,
            jersey = JerseyKit(0xFF7F1D1D, 0xFF450A0A, 0xFFFACC15, 0xFFFDE047, JerseyPattern.FLAME_DIAGONAL, "WINDIES"),
            squad = listOf(
                p("wi_1", "Brandon King", "WI", PlayerRole.BATTER, 53, 32, 87, 18, 85, 10.0, cap = true),
                p("wi_2", "Evin Lewis", "WI", PlayerRole.BATTER, 17, 34, 86, 15, 83, 9.5),
                p("wi_3", "Shai Hope", "WI", PlayerRole.WICKET_KEEPER, 4, 33, 89, 15, 88, 12.0),
                p("wi_4", "Nicholas Pooran", "WI", PlayerRole.WICKET_KEEPER, 29, 31, 93, 15, 87, 17.0),
                p("wi_5", "Shimron Hetmyer", "WI", PlayerRole.BATTER, 2, 29, 86, 20, 87, 10.5),
                p("wi_6", "Sherfane Rutherford", "WI", PlayerRole.BATTER, 50, 28, 85, 42, 84, 9.0),
                p("wi_7", "Romario Shepherd", "WI", PlayerRole.ALL_ROUNDER, 16, 32, 82, 84, 84, 10.0),
                p("wi_8", "Jason Holder", "WI", PlayerRole.ALL_ROUNDER, 98, 35, 74, 86, 84, 10.5),
                p("wi_9", "Akeal Hosein", "WI", PlayerRole.SPIN_BOWLER, 21, 33, 56, 89, 85, 11.0),
                p("wi_10", "Gudakesh Motie", "WI", PlayerRole.SPIN_BOWLER, 64, 31, 52, 88, 82, 10.0),
                p("wi_11", "Shamar Joseph", "WI", PlayerRole.PACE_BOWLER, 70, 27, 32, 91, 82, 12.0),
                p("wi_12", "Jayden Seales", "WI", PlayerRole.PACE_BOWLER, 24, 25, 28, 89, 81, 10.0)
            )
        ),
        TeamClub(
            id = "icc_ban",
            leagueId = LeagueId.ICC,
            name = "Bangladesh",
            shortCode = "BAN",
            homeGround = "Sher-e-Bangla Stadium",
            city = "Dhaka",
            titlesWon = 0,
            jersey = JerseyKit(0xFF15803D, 0xFF052E16, 0xFFDC2626, 0xFFFFFFFF, JerseyPattern.ROYAL_SASH, "TIGERS"),
            squad = listOf(
                p("ban_1", "Tanzid Hasan", "BAN", PlayerRole.BATTER, 97, 26, 84, 18, 82, 7.5),
                p("ban_2", "Parvez Hossain Emon", "BAN", PlayerRole.BATTER, 10, 24, 82, 15, 81, 6.5),
                p("ban_3", "Litton Das", "BAN", PlayerRole.WICKET_KEEPER, 16, 32, 86, 15, 87, 10.5, cap = true),
                p("ban_4", "Towhid Hridoy", "BAN", PlayerRole.BATTER, 77, 26, 87, 22, 86, 10.0),
                p("ban_5", "Saif Hassan", "BAN", PlayerRole.BATTER, 5, 28, 81, 42, 83, 6.0),
                p("ban_6", "Nurul Hasan", "BAN", PlayerRole.WICKET_KEEPER, 81, 33, 79, 15, 87, 6.5),
                p("ban_7", "Mahedi Hasan", "BAN", PlayerRole.ALL_ROUNDER, 55, 32, 72, 84, 84, 8.0),
                p("ban_8", "Rishad Hossain", "BAN", PlayerRole.SPIN_BOWLER, 22, 24, 48, 87, 83, 9.5),
                p("ban_9", "Taskin Ahmed", "BAN", PlayerRole.PACE_BOWLER, 3, 31, 34, 89, 80, 11.0),
                p("ban_10", "Mustafizur Rahman", "BAN", PlayerRole.PACE_BOWLER, 90, 31, 24, 91, 79, 12.0),
                p("ban_11", "Nahid Rana", "BAN", PlayerRole.PACE_BOWLER, 18, 24, 24, 89, 79, 11.5),
                p("ban_12", "Shoriful Islam", "BAN", PlayerRole.PACE_BOWLER, 47, 25, 28, 86, 80, 8.5)
            )
        ),
        TeamClub(
            id = "icc_afg",
            leagueId = LeagueId.ICC,
            name = "Afghanistan",
            shortCode = "AFG",
            homeGround = "Sharjah Cricket Stadium",
            city = "Sharjah",
            titlesWon = 0,
            jersey = JerseyKit(0xFF1D4ED8, 0xFF1E3A8A, 0xFFDC2626, 0xFFFFFFFF, JerseyPattern.ROYAL_CHEVRON, "ATALAN"),
            squad = listOf(
                p("afg_1", "Rahmanullah Gurbaz", "AFG", PlayerRole.WICKET_KEEPER, 21, 25, 89, 15, 86, 13.0),
                p("afg_2", "Ibrahim Zadran", "AFG", PlayerRole.BATTER, 18, 25, 88, 25, 85, 11.5),
                p("afg_3", "Sediqullah Atal", "AFG", PlayerRole.BATTER, 26, 25, 84, 18, 83, 8.0),
                p("afg_4", "Azmatullah Omarzai", "AFG", PlayerRole.ALL_ROUNDER, 9, 26, 84, 85, 85, 11.5),
                p("afg_5", "Mohammad Nabi", "AFG", PlayerRole.ALL_ROUNDER, 7, 41, 80, 84, 83, 9.0),
                p("afg_6", "Gulbadin Naib", "AFG", PlayerRole.ALL_ROUNDER, 14, 35, 79, 80, 84, 8.0),
                p("afg_7", "Rashid Khan", "AFG", PlayerRole.SPIN_BOWLER, 19, 28, 72, 96, 90, 18.0, cap = true),
                p("afg_8", "Noor Ahmad", "AFG", PlayerRole.SPIN_BOWLER, 15, 21, 32, 91, 81, 13.0),
                p("afg_9", "Mujeeb Ur Rahman", "AFG", PlayerRole.SPIN_BOWLER, 88, 25, 38, 89, 80, 10.5),
                p("afg_10", "Fazalhaq Farooqi", "AFG", PlayerRole.PACE_BOWLER, 5, 26, 28, 90, 81, 11.0),
                p("afg_11", "Naveen-ul-Haq", "AFG", PlayerRole.PACE_BOWLER, 78, 27, 32, 88, 81, 10.5)
            )
        ),

        // ==================== BBL 16 EXPANSION (ALL 8 REAL TEAMS) ====================
        TeamClub(
            id = "bbl_str",
            leagueId = LeagueId.BBL,
            name = "Adelaide Strikers",
            shortCode = "STR",
            homeGround = "Adelaide Oval",
            city = "Adelaide",
            titlesWon = 1,
            jersey = JerseyKit(0xFF0284C7, 0xFF0C4A6E, 0xFF38BDF8, 0xFFFFFFFF, JerseyPattern.LIGHTNING_V, "BKT"),
            squad = listOf(
                p("str_1", "Matthew Short", "AUS", PlayerRole.ALL_ROUNDER, 2, 31, 89, 76, 87, 12.0, cap = true),
                p("str_2", "Alex Carey", "AUS", PlayerRole.WICKET_KEEPER, 5, 35, 86, 15, 90, 9.5),
                p("str_3", "Mark Chapman", "NZ", PlayerRole.BATTER, 80, 32, 85, 35, 85, 8.0, overseas = true),
                p("str_4", "Ben Stokes", "ENG", PlayerRole.ALL_ROUNDER, 55, 35, 88, 86, 92, 15.0, overseas = true),
                p("str_5", "Mackenzie Harvey", "AUS", PlayerRole.BATTER, 15, 26, 80, 22, 86, 5.0),
                p("str_6", "Jason Sangha", "AUS", PlayerRole.BATTER, 23, 27, 81, 45, 83, 4.5),
                p("str_7", "Liam Scott", "AUS", PlayerRole.ALL_ROUNDER, 6, 26, 83, 79, 84, 6.5),
                p("str_8", "Thomas Kelly", "AUS", PlayerRole.BATTER, 31, 26, 78, 25, 82, 4.0),
                p("str_9", "Haris Rauf", "PAK", PlayerRole.PACE_BOWLER, 97, 33, 26, 91, 80, 11.5, overseas = true),
                p("str_10", "Henry Thornton", "AUS", PlayerRole.PACE_BOWLER, 58, 30, 30, 85, 79, 6.0),
                p("str_11", "Lloyd Pope", "AUS", PlayerRole.SPIN_BOWLER, 24, 27, 22, 85, 78, 6.0)
            )
        ),
        TeamClub(
            id = "bbl_hea",
            leagueId = LeagueId.BBL,
            name = "Brisbane Heat",
            shortCode = "HEA",
            homeGround = "The Gabba",
            city = "Brisbane",
            titlesWon = 2,
            jersey = JerseyKit(0xFF06B6D4, 0xFF0E7490, 0xFFFDE047, 0xFFFFFFFF, JerseyPattern.FLAME_DIAGONAL, "KFC"),
            squad = listOf(
                p("hea_1", "Usman Khawaja", "AUS", PlayerRole.BATTER, 1, 40, 88, 18, 82, 9.0),
                p("hea_2", "Max Bryant", "AUS", PlayerRole.BATTER, 17, 27, 82, 20, 85, 5.5),
                p("hea_3", "Nathan McSweeney", "AUS", PlayerRole.ALL_ROUNDER, 38, 27, 84, 64, 86, 7.5, cap = true),
                p("hea_4", "Marnus Labuschagne", "AUS", PlayerRole.BATTER, 33, 32, 88, 56, 91, 10.5),
                p("hea_5", "Matt Renshaw", "AUS", PlayerRole.BATTER, 77, 30, 85, 42, 85, 8.0),
                p("hea_6", "Jimmy Peirson", "AUS", PlayerRole.WICKET_KEEPER, 59, 34, 80, 15, 88, 6.5),
                p("hea_7", "Bevon Jacobs", "NZ", PlayerRole.BATTER, 5, 24, 82, 25, 84, 6.0, overseas = true),
                p("hea_8", "Michael Neser", "AUS", PlayerRole.ALL_ROUNDER, 20, 36, 72, 86, 86, 8.5),
                p("hea_9", "Jack Wildermuth", "AUS", PlayerRole.ALL_ROUNDER, 24, 33, 76, 83, 84, 7.0),
                p("hea_10", "Xavier Bartlett", "AUS", PlayerRole.PACE_BOWLER, 19, 28, 38, 88, 81, 9.0),
                p("hea_11", "Spencer Johnson", "AUS", PlayerRole.PACE_BOWLER, 45, 31, 26, 88, 80, 8.5)
            )
        ),
        TeamClub(
            id = "bbl_ren",
            leagueId = LeagueId.BBL,
            name = "Melbourne Renegades",
            shortCode = "REN",
            homeGround = "Marvel Stadium",
            city = "Melbourne",
            titlesWon = 1,
            jersey = JerseyKit(0xFFDC2626, 0xFF111827, 0xFFF87171, 0xFFFFFFFF, JerseyPattern.TIGER_SLASH, "KFC"),
            squad = listOf(
                p("ren_1", "Josh Brown", "AUS", PlayerRole.BATTER, 12, 33, 85, 22, 80, 6.5),
                p("ren_2", "Jake Fraser-McGurk", "AUS", PlayerRole.BATTER, 23, 24, 86, 20, 89, 8.5),
                p("ren_3", "Jonny Bairstow", "ENG", PlayerRole.WICKET_KEEPER, 51, 37, 88, 15, 86, 10.5, overseas = true),
                p("ren_4", "Michael Bracewell", "NZ", PlayerRole.ALL_ROUNDER, 4, 35, 84, 83, 85, 8.5, overseas = true),
                p("ren_5", "Harry Dixon", "AUS", PlayerRole.BATTER, 29, 21, 79, 32, 84, 4.0),
                p("ren_6", "Oliver Peake", "AUS", PlayerRole.ALL_ROUNDER, 14, 20, 78, 65, 83, 3.8),
                p("ren_7", "Will Sutherland", "AUS", PlayerRole.ALL_ROUNDER, 3, 27, 74, 85, 87, 8.0, cap = true),
                p("ren_8", "Tom Rogers", "AUS", PlayerRole.PACE_BOWLER, 33, 32, 42, 85, 80, 6.5),
                p("ren_9", "Gurinder Sandhu", "AUS", PlayerRole.PACE_BOWLER, 20, 33, 35, 86, 79, 7.0),
                p("ren_10", "Brendan Doggett", "AUS", PlayerRole.PACE_BOWLER, 36, 32, 26, 84, 79, 5.5),
                p("ren_11", "Caleb Jewell", "AUS", PlayerRole.BATTER, 7, 29, 80, 20, 83, 4.5)
            )
        ),
        TeamClub(
            id = "bbl_thu",
            leagueId = LeagueId.BBL,
            name = "Sydney Thunder",
            shortCode = "THU",
            homeGround = "Sydney Showground Stadium",
            city = "Sydney",
            titlesWon = 1,
            jersey = JerseyKit(0xFF84CC16, 0xFF14532D, 0xFFBEF264, 0xFF0F172A, JerseyPattern.LIGHTNING_V, "KFC"),
            squad = listOf(
                p("thu_1", "David Warner", "AUS", PlayerRole.BATTER, 31, 40, 91, 20, 89, 13.0, cap = true),
                p("thu_2", "Cameron Bancroft", "AUS", PlayerRole.BATTER, 1, 34, 84, 15, 88, 7.5),
                p("thu_3", "Sam Konstas", "AUS", PlayerRole.BATTER, 5, 21, 83, 25, 85, 6.5),
                p("thu_4", "Sam Billings", "ENG", PlayerRole.WICKET_KEEPER, 7, 35, 84, 15, 90, 8.0, overseas = true),
                p("thu_5", "Matthew Gilkes", "AUS", PlayerRole.WICKET_KEEPER, 22, 27, 81, 15, 84, 5.5),
                p("thu_6", "Daniel Sams", "AUS", PlayerRole.ALL_ROUNDER, 95, 34, 72, 85, 84, 8.0),
                p("thu_7", "Chris Green", "AUS", PlayerRole.ALL_ROUNDER, 93, 33, 66, 85, 86, 7.5),
                p("thu_8", "Nathan McAndrew", "AUS", PlayerRole.PACE_BOWLER, 44, 33, 52, 84, 82, 6.5),
                p("thu_9", "Lockie Ferguson", "NZ", PlayerRole.PACE_BOWLER, 69, 35, 28, 90, 83, 10.5, overseas = true),
                p("thu_10", "Trent Boult", "NZ", PlayerRole.PACE_BOWLER, 18, 37, 32, 92, 84, 12.0, overseas = true),
                p("thu_11", "Tanveer Sangha", "AUS", PlayerRole.SPIN_BOWLER, 17, 25, 30, 86, 80, 7.0)
            )
        ),

        // ==================== SA20 2026-27 EXPANSION (ALL 6 REAL TEAMS) ====================
        TeamClub(
            id = "sa_sec",
            leagueId = LeagueId.SA20,
            name = "Sunrisers Eastern Cape",
            shortCode = "SEC",
            homeGround = "St George's Park",
            city = "Gqeberha",
            titlesWon = 3,
            jersey = JerseyKit(0xFFEA580C, 0xFF111827, 0xFFFDBA74, 0xFFFFFFFF, JerseyPattern.FLAME_DIAGONAL, "BETWAY"),
            squad = listOf(
                p("sec_1", "Quinton de Kock", "SA", PlayerRole.WICKET_KEEPER, 12, 34, 91, 15, 88, 12.5),
                p("sec_2", "Mitchell Marsh", "AUS", PlayerRole.ALL_ROUNDER, 8, 35, 89, 77, 86, 11.5, overseas = true),
                p("sec_3", "Matthew Breetzke", "SA", PlayerRole.BATTER, 14, 28, 84, 20, 85, 6.5),
                p("sec_4", "Tristan Stubbs", "SA", PlayerRole.WICKET_KEEPER, 30, 26, 89, 45, 90, 12.0, cap = true),
                p("sec_5", "James Coles", "ENG", PlayerRole.ALL_ROUNDER, 24, 22, 82, 80, 85, 7.0, overseas = true),
                p("sec_6", "Lewis Gregory", "ENG", PlayerRole.ALL_ROUNDER, 22, 34, 76, 83, 83, 6.5, overseas = true),
                p("sec_7", "Marco Jansen", "SA", PlayerRole.ALL_ROUNDER, 70, 26, 75, 90, 85, 11.5),
                p("sec_8", "Senuran Muthusamy", "SA", PlayerRole.ALL_ROUNDER, 11, 32, 70, 84, 83, 6.0),
                p("sec_9", "Anrich Nortje", "SA", PlayerRole.PACE_BOWLER, 20, 33, 28, 91, 81, 10.5),
                p("sec_10", "Adam Milne", "NZ", PlayerRole.PACE_BOWLER, 20, 34, 30, 88, 82, 8.5, overseas = true),
                p("sec_11", "Rishad Hossain", "BAN", PlayerRole.SPIN_BOWLER, 22, 24, 42, 86, 82, 7.0, overseas = true)
            )
        ),
        TeamClub(
            id = "sa_pc",
            leagueId = LeagueId.SA20,
            name = "Pretoria Capitals",
            shortCode = "PC",
            homeGround = "SuperSport Park",
            city = "Centurion",
            titlesWon = 0,
            jersey = JerseyKit(0xFF0EA5E9, 0xFF0C4A6E, 0xFFE0F2FE, 0xFFFFFFFF, JerseyPattern.CLASSIC_BAND, "BETWAY"),
            squad = listOf(
                p("pc_1", "Phil Salt", "ENG", PlayerRole.WICKET_KEEPER, 28, 30, 90, 15, 86, 11.5, overseas = true),
                p("pc_2", "Matthew Short", "AUS", PlayerRole.ALL_ROUNDER, 2, 31, 88, 76, 87, 9.5, overseas = true),
                p("pc_3", "Rassie van der Dussen", "SA", PlayerRole.BATTER, 72, 37, 86, 20, 86, 8.0),
                p("pc_4", "Dewald Brevis", "SA", PlayerRole.BATTER, 17, 23, 87, 45, 85, 8.5),
                p("pc_5", "Sherfane Rutherford", "WI", PlayerRole.BATTER, 50, 28, 85, 42, 84, 8.0, overseas = true),
                p("pc_6", "Andre Russell", "WI", PlayerRole.ALL_ROUNDER, 12, 38, 89, 85, 86, 13.0, overseas = true),
                p("pc_7", "Temba Bavuma", "SA", PlayerRole.BATTER, 11, 36, 84, 18, 90, 6.0),
                p("pc_8", "Wihan Lubbe", "SA", PlayerRole.ALL_ROUNDER, 9, 34, 78, 75, 83, 5.0),
                p("pc_9", "Keshav Maharaj", "SA", PlayerRole.SPIN_BOWLER, 16, 36, 52, 90, 82, 9.5, cap = true),
                p("pc_10", "Lungi Ngidi", "SA", PlayerRole.PACE_BOWLER, 22, 30, 28, 89, 81, 8.5),
                p("pc_11", "Lizaad Williams", "SA", PlayerRole.PACE_BOWLER, 6, 33, 30, 85, 79, 6.0)
            )
        ),

        // ==================== ALL-TIME GREATS & WORLD XI (LEGENDS) ====================
        TeamClub(
            id = "atg_world",
            leagueId = LeagueId.LEGENDS,
            name = "World All-Time XI",
            shortCode = "WXI",
            homeGround = "Lord's Cricket Ground",
            city = "London",
            titlesWon = 5,
            jersey = JerseyKit(0xFF0F172A, 0xFF1E293B, 0xFFF5C451, 0xFFFDE047, JerseyPattern.ROYAL_CHEVRON, "WORLD XI"),
            squad = listOf(
                p("wxi_1", "Sachin Tendulkar", "IND", PlayerRole.BATTER, 10, 35, 99, 58, 88, 30.0, cap = true),
                p("wxi_2", "Adam Gilchrist", "AUS", PlayerRole.WICKET_KEEPER, 18, 33, 94, 15, 95, 22.0),
                p("wxi_3", "Vivian Richards", "WI", PlayerRole.BATTER, 9, 32, 97, 52, 92, 26.0),
                p("wxi_4", "Brian Lara", "WI", PlayerRole.BATTER, 9, 34, 98, 25, 86, 25.0),
                p("wxi_5", "AB de Villiers", "SA", PlayerRole.BATTER, 17, 32, 98, 28, 96, 28.0),
                p("wxi_6", "Jacques Kallis", "SA", PlayerRole.ALL_ROUNDER, 3, 34, 95, 90, 91, 26.0),
                p("wxi_7", "Wasim Akram", "PAK", PlayerRole.PACE_BOWLER, 33, 32, 62, 98, 85, 25.0),
                p("wxi_8", "Shane Warne", "AUS", PlayerRole.SPIN_BOWLER, 23, 33, 56, 99, 86, 27.0),
                p("wxi_9", "Dale Steyn", "SA", PlayerRole.PACE_BOWLER, 8, 30, 36, 98, 86, 24.0),
                p("wxi_10", "Muttiah Muralitharan", "SL", PlayerRole.SPIN_BOWLER, 800, 32, 28, 99, 82, 26.0),
                p("wxi_11", "Glenn McGrath", "AUS", PlayerRole.PACE_BOWLER, 11, 33, 32, 98, 83, 24.0)
            )
        ),
        TeamClub(
            id = "atg_ind",
            leagueId = LeagueId.LEGENDS,
            name = "India Legends XI",
            shortCode = "IND-L",
            homeGround = "Wankhede Stadium",
            city = "Mumbai",
            titlesWon = 4,
            jersey = JerseyKit(0xFF0284C7, 0xFF0C4A6E, 0xFFF97316, 0xFFFFFFFF, JerseyPattern.TIGER_SLASH, "LEGENDS"),
            squad = listOf(
                p("indl_1", "Virender Sehwag", "IND", PlayerRole.BATTER, 44, 31, 95, 55, 84, 21.0),
                p("indl_2", "Sachin Tendulkar", "IND", PlayerRole.BATTER, 10, 34, 99, 58, 88, 30.0),
                p("indl_3", "Rahul Dravid", "IND", PlayerRole.BATTER, 19, 34, 95, 25, 92, 20.0),
                p("indl_4", "Yuvraj Singh", "IND", PlayerRole.ALL_ROUNDER, 12, 29, 92, 76, 93, 22.0),
                p("indl_5", "MS Dhoni", "IND", PlayerRole.WICKET_KEEPER, 7, 32, 93, 20, 97, 26.0, cap = true),
                p("indl_6", "Suresh Raina", "IND", PlayerRole.ALL_ROUNDER, 3, 29, 88, 66, 96, 16.0),
                p("indl_7", "Kapil Dev", "IND", PlayerRole.ALL_ROUNDER, 83, 30, 86, 92, 90, 24.0),
                p("indl_8", "Harbhajan Singh", "IND", PlayerRole.SPIN_BOWLER, 3, 31, 56, 91, 83, 16.0),
                p("indl_9", "Anil Kumble", "IND", PlayerRole.SPIN_BOWLER, 37, 34, 48, 96, 82, 21.0),
                p("indl_10", "Zaheer Khan", "IND", PlayerRole.PACE_BOWLER, 34, 31, 42, 93, 82, 19.0),
                p("indl_11", "Javagal Srinath", "IND", PlayerRole.PACE_BOWLER, 65, 32, 38, 90, 80, 15.0)
            )
        ),
        TeamClub(
            id = "atg_aus",
            leagueId = LeagueId.LEGENDS,
            name = "Australia Legends XI",
            shortCode = "AUS-L",
            homeGround = "Melbourne Cricket Ground",
            city = "Melbourne",
            titlesWon = 5,
            jersey = JerseyKit(0xFFFACC15, 0xFF14532D, 0xFF15803D, 0xFF0F172A, JerseyPattern.CLASSIC_BAND, "INVINCIBLES"),
            squad = listOf(
                p("ausl_1", "Matthew Hayden", "AUS", PlayerRole.BATTER, 28, 33, 94, 25, 89, 20.0),
                p("ausl_2", "Adam Gilchrist", "AUS", PlayerRole.WICKET_KEEPER, 18, 32, 94, 15, 95, 22.0),
                p("ausl_3", "Ricky Ponting", "AUS", PlayerRole.BATTER, 14, 32, 97, 32, 95, 26.0, cap = true),
                p("ausl_4", "Michael Clarke", "AUS", PlayerRole.BATTER, 23, 32, 91, 64, 91, 17.0),
                p("ausl_5", "Andrew Symonds", "AUS", PlayerRole.ALL_ROUNDER, 63, 31, 88, 78, 96, 18.0),
                p("ausl_6", "Shane Watson", "AUS", PlayerRole.ALL_ROUNDER, 33, 32, 90, 84, 86, 19.0),
                p("ausl_7", "Michael Hussey", "AUS", PlayerRole.BATTER, 48, 34, 93, 36, 91, 19.0),
                p("ausl_8", "Brett Lee", "AUS", PlayerRole.PACE_BOWLER, 58, 30, 52, 94, 88, 20.0),
                p("ausl_9", "Mitchell Johnson", "AUS", PlayerRole.PACE_BOWLER, 25, 32, 62, 94, 84, 20.0),
                p("ausl_10", "Shane Warne", "AUS", PlayerRole.SPIN_BOWLER, 23, 33, 56, 99, 86, 27.0),
                p("ausl_11", "Glenn McGrath", "AUS", PlayerRole.PACE_BOWLER, 11, 33, 32, 98, 83, 24.0)
            )
        ),
        TeamClub(
            id = "atg_t20",
            leagueId = LeagueId.LEGENDS,
            name = "T20 Universe Icons",
            shortCode = "T20-X",
            homeGround = "Eden Gardens",
            city = "Kolkata",
            titlesWon = 3,
            jersey = JerseyKit(0xFF7C3AED, 0xFF1E1B4B, 0xFFF5C451, 0xFFFDE047, JerseyPattern.LIGHTNING_V, "ICONS"),
            squad = listOf(
                p("t20x_1", "Chris Gayle", "WI", PlayerRole.BATTER, 333, 34, 96, 54, 82, 24.0),
                p("t20x_2", "Brendon McCullum", "NZ", PlayerRole.WICKET_KEEPER, 42, 32, 92, 15, 93, 19.0),
                p("t20x_3", "AB de Villiers", "SA", PlayerRole.BATTER, 17, 32, 98, 25, 96, 28.0, cap = true),
                p("t20x_4", "Suresh Raina", "IND", PlayerRole.ALL_ROUNDER, 3, 29, 90, 68, 96, 17.0),
                p("t20x_5", "Kieron Pollard", "WI", PlayerRole.ALL_ROUNDER, 55, 32, 91, 80, 92, 20.0),
                p("t20x_6", "Andre Russell", "WI", PlayerRole.ALL_ROUNDER, 12, 31, 93, 88, 90, 22.0),
                p("t20x_7", "Dwayne Bravo", "WI", PlayerRole.ALL_ROUNDER, 47, 33, 76, 92, 91, 19.0),
                p("t20x_8", "Sunil Narine", "WI", PlayerRole.SPIN_BOWLER, 74, 32, 82, 95, 84, 21.0),
                p("t20x_9", "Shane Warne", "AUS", PlayerRole.SPIN_BOWLER, 23, 35, 52, 97, 84, 23.0),
                p("t20x_10", "Lasith Malinga", "SL", PlayerRole.PACE_BOWLER, 99, 32, 32, 97, 82, 25.0),
                p("t20x_11", "Dale Steyn", "SA", PlayerRole.PACE_BOWLER, 8, 31, 36, 97, 85, 23.0)
            )
        )

    )

    val superstarAuctionPool: List<Player> = listOf(
        p("auc_1", "Babar Azam", "PAK", PlayerRole.BATTER, 56, 32, 92, 20, 86, 14.0, overseas = true),
        p("auc_2", "Shaheen Shah Afridi", "PAK", PlayerRole.PACE_BOWLER, 10, 26, 42, 93, 82, 16.5, overseas = true),
        p("auc_3", "Rachin Ravindra", "NZ", PlayerRole.ALL_ROUNDER, 8, 27, 90, 79, 88, 15.0, overseas = true),
        p("auc_4", "Cameron Green", "AUS", PlayerRole.ALL_ROUNDER, 42, 27, 88, 85, 91, 17.5, overseas = true),
        p("auc_5", "Harry Brook", "ENG", PlayerRole.BATTER, 88, 27, 94, 32, 90, 19.0, overseas = true),
        p("auc_6", "Shai Hope", "WI", PlayerRole.WICKET_KEEPER, 4, 33, 88, 15, 87, 9.5, overseas = true),
        p("auc_7", "Romario Shepherd", "WI", PlayerRole.ALL_ROUNDER, 16, 32, 82, 84, 84, 8.5, overseas = true),
        p("auc_8", "Daryl Mitchell", "NZ", PlayerRole.ALL_ROUNDER, 75, 35, 89, 72, 87, 12.0, overseas = true),
        p("auc_9", "Pathum Nissanka", "SL", PlayerRole.BATTER, 18, 28, 90, 20, 87, 11.5, overseas = true),
        p("auc_10", "Varun Chakravarthy", "IND", PlayerRole.SPIN_BOWLER, 29, 35, 22, 93, 79, 13.5),
        p("auc_11", "Suryakumar Yadav", "IND", PlayerRole.BATTER, 63, 36, 95, 22, 89, 20.0),
        p("auc_12", "Jasprit Bumrah", "IND", PlayerRole.PACE_BOWLER, 93, 33, 32, 98, 84, 24.0)
    )

    fun teamsForLeague(leagueId: LeagueId): List<TeamClub> =
        allTeams.filter { it.leagueId == leagueId }

    fun getTeamById(id: String): TeamClub =
        allTeams.firstOrNull { it.id == id } ?: allTeams.first()

    val mentorsCatalog: List<MentorProfile> = listOf(
        MentorProfile("m_dhoni", "MS Dhoni", "csk", "Captain Cool • Finishers", 4.0, 4, 2, "Boosts death-over composure & chase IQ"),
        MentorProfile("m_ganguly", "Sourav Ganguly", "sa_pc", "Tactical Captaincy", 3.5, 3, 2, "Builds fearless powerplay aggression"),
        MentorProfile("m_murali", "Muttiah Muralitharan", "srh", "Spin Wizard", 3.5, 1, 5, "Unlocks extra drift & turn on worn decks"),
        MentorProfile("m_vettori", "Daniel Vettori", "srh", "Head Coach Tactics", 3.0, 2, 4, "Disciplined bowling plans & tight economy"),
        MentorProfile("m_paine", "Tim Paine", "bbl_str", "Keepers & Leadership", 2.5, 2, 2, "Improves field settings & catching"),
        MentorProfile("m_flintoff", "Andrew Flintoff", "bbl_thu", "Fast Bowling Fire", 3.5, 3, 4, "Sharpens pace bowlers & lower-order power")
    )

    val sponsorOffers: List<SponsorDeal> = listOf(
        SponsorDeal("sp_starter", "Regional Telecom", "Jersey Sleeve", 0.0, 0.8),
        SponsorDeal("sp_fin", "Aura Fintech India", "Front Jersey", 4.5, 1.5),
        SponsorDeal("sp_air", "Global Skies Air", "Title Partner", 8.0, 2.2),
        SponsorDeal("sp_auto", "Apex Motors EV", "Premium Kit", 12.0, 3.0)
    )

    fun generateYouthProspects(seedOffset: Int = 0): List<YouthProspect> {
        val base = listOf(
            YouthProspect("y_${seedOffset}_1", "Arjun Nair", "IND", PlayerRole.BATTER, 19, 78, 22, 80, 93, 2.2),
            YouthProspect("y_${seedOffset}_2", "Kavin Rao", "IND", PlayerRole.PACE_BOWLER, 18, 30, 81, 79, 94, 2.5),
            YouthProspect("y_${seedOffset}_3", "Rohan Shetty", "IND", PlayerRole.ALL_ROUNDER, 20, 76, 77, 84, 92, 3.0),
            YouthProspect("y_${seedOffset}_4", "Samir Patel", "IND", PlayerRole.SPIN_BOWLER, 19, 34, 80, 78, 91, 2.0),
            YouthProspect("y_${seedOffset}_5", "Liam Brooks", "AUS", PlayerRole.ALL_ROUNDER, 19, 79, 75, 83, 93, 3.2)
        )
        return base
    }
}
