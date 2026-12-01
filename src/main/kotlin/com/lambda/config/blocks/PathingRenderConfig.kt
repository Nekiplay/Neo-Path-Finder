package com.lambda.config.blocks

import java.awt.Color

interface PathingRenderConfig {
	val enabled: Boolean
	val depthTest: Boolean

	val renderCoarseRoute: Boolean
	val renderTrajectory: Boolean
	val renderJumpMarkers: Boolean
	val renderUseMarkers: Boolean
	val renderSplices: Boolean
	val renderTrail: Boolean
	val renderGoal: Boolean
	val renderImprovements: Boolean
	val renderPlanning: Boolean
	val renderCandidates: Boolean
	val renderPlanGraph: Boolean
	val renderPlanGraphPace: Boolean
	val renderSearchTree: Boolean
	val renderSearchTreeNodes: Boolean
	val renderGraph: Boolean
	val renderGraphFrontier: Boolean
	val renderGraphEdges: Boolean
	val renderGraphCells: Boolean

	val coarseWidth: Int
	val trajectoryWidth: Int
	val trailWidth: Int
	val searchTreeWidth: Int
	val graphEdgeWidth: Int
	val graphNodeSize: Double
	val searchTreeNodeSize: Double
	val junctionSize: Double

	val graphRadius: Double
	val graphCellBudget: Int
	val graphEdgeBudget: Int

	val walkColor: Color
	val stepUpColor: Color
	val walkOffColor: Color
	val dropColor: Color
	val jumpColor: Color
	val bounceColor: Color
	val climbColor: Color
	val swimColor: Color
	val unknownMovementColor: Color

	val trajectoryColor: Color
	val executedColor: Color
	val trailColor: Color
	val jumpMarkerColor: Color
	val useMarkerColor: Color
	val spliceColor: Color
	val stopColor: Color
	val partialStopColor: Color
	val goalColor: Color
	val improvementAddedColor: Color
	val improvementRemovedColor: Color
	val improvementOldestRemovedColor: Color

	val attemptColor: Color
	val rejectColor: Color
	val bestCandidateColor: Color
	val candidateColor: Color

	val graphNearColor: Color
	val graphFarColor: Color
	val graphUnreachableColor: Color
	val graphFrontierColor: Color
	val graphAnchorColor: Color

	val junctionColor: Color
	val unsettledJunctionColor: Color
	val segmentFastColor: Color
	val segmentSlowColor: Color

	val spineColor: Color
	val treeBestColor: Color
	val treeOpenColor: Color
	val treeParkedColor: Color
	val treeSpentColor: Color
	val treeInteriorColor: Color
}

object DefaultPathingRenderConfig : PathingRenderConfig {
	override val enabled = true
	override val depthTest = false

	override val renderCoarseRoute = true
	override val renderTrajectory = true
	override val renderJumpMarkers = true
	override val renderUseMarkers = true
	override val renderSplices = false
	override val renderTrail = true
	override val renderGoal = true
	override val renderImprovements = true
	override val renderPlanning = false
	override val renderCandidates = false
	override val renderPlanGraph = false
	override val renderPlanGraphPace = false
	override val renderSearchTree = false
	override val renderSearchTreeNodes = true
	override val renderGraph = false
	override val renderGraphFrontier = true
	override val renderGraphEdges = true
	override val renderGraphCells = false

	override val coarseWidth = 28
	override val trajectoryWidth = 64
	override val trailWidth = 24
	override val searchTreeWidth = 18
	override val graphEdgeWidth = 10
	override val graphNodeSize = 0.5
	override val searchTreeNodeSize = 0.1
	override val junctionSize = 0.18

	override val graphRadius = 96.0
	override val graphCellBudget = 16384
	override val graphEdgeBudget = 32768

	override val walkColor = Color(96, 165, 250, 230)
	override val stepUpColor = Color(129, 140, 248, 230)
	override val walkOffColor = Color(56, 189, 248, 230)
	override val dropColor = Color(45, 212, 191, 230)
	override val jumpColor = Color(251, 146, 60, 235)
	override val bounceColor = Color(163, 230, 53, 235)
	override val climbColor = Color(232, 121, 249, 235)
	override val swimColor = Color(59, 130, 246, 235)
	override val unknownMovementColor = Color(203, 213, 225, 200)

	override val trajectoryColor = Color(52, 211, 153, 245)
	override val executedColor = Color(148, 163, 184, 120)
	override val trailColor = Color(255, 255, 255, 235)
	override val jumpMarkerColor = Color(253, 224, 71, 240)
	override val useMarkerColor = Color(96, 165, 250, 240)
	override val spliceColor = Color(125, 211, 252, 220)
	override val stopColor = Color(52, 211, 153, 255)
	override val partialStopColor = Color(251, 191, 36, 255)
	override val goalColor = Color(250, 204, 21, 255)
	override val improvementAddedColor = Color(74, 222, 128, 245)
	override val improvementRemovedColor = Color(239, 68, 68, 230)
	override val improvementOldestRemovedColor = Color(254, 202, 202, 110)

	override val attemptColor = Color(52, 211, 153, 110)
	override val rejectColor = Color(248, 113, 113, 255)
	override val bestCandidateColor = Color(253, 224, 71, 240)
	override val candidateColor = Color(167, 139, 250, 120)

	override val graphNearColor = Color(52, 211, 153, 170)
	override val graphFarColor = Color(67, 56, 202, 160)
	override val graphUnreachableColor = Color(60, 60, 70, 120)
	override val graphFrontierColor = Color(251, 146, 60, 235)
	override val graphAnchorColor = Color(232, 121, 249, 230)

	override val junctionColor = Color(125, 211, 252, 240)
	override val unsettledJunctionColor = Color(251, 146, 60, 200)
	override val segmentFastColor = Color(52, 211, 153, 220)
	override val segmentSlowColor = Color(248, 113, 113, 220)

	override val spineColor = Color(52, 211, 153, 245)
	override val treeBestColor = Color(253, 224, 71, 240)
	override val treeOpenColor = Color(251, 146, 60, 200)
	override val treeParkedColor = Color(167, 139, 250, 170)
	override val treeSpentColor = Color(120, 120, 130, 120)
	override val treeInteriorColor = Color(90, 110, 140, 90)
}
