package com.nekiplay.neopathfinder.pathing.render

import com.lambda.config.blocks.PathingRenderConfig
import com.lambda.core.Loadable
import com.mojang.blaze3d.vertex.PoseStack
import com.mojang.blaze3d.vertex.VertexConsumer
import com.nekiplay.neopathfinder.pathing.api.PathingService
import com.nekiplay.neopathfinder.pathing.debug.PlanningDebugChannel
import com.nekiplay.neopathfinder.pathing.search.SearchNodeRole
import com.nekiplay.neopathfinder.pathing.coarse.CoarseRoutePlan
import com.nekiplay.neopathfinder.pathing.core.MovementId
import com.nekiplay.neopathfinder.pathing.core.Stance
import com.nekiplay.neopathfinder.pathing.search.PublishedPath
import com.nekiplay.neopathfinder.pathing.session.PathingSession
import com.nekiplay.neopathfinder.pathing.world.edit.DoorRules
import com.nekiplay.neopathfinder.util.render.VFRenderLayers
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext
import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.SubmitNodeCollector
import net.minecraft.client.renderer.rendertype.RenderType
import net.minecraft.client.renderer.rendertype.RenderTypes
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import java.awt.Color
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.tan

/**
 * World-space renderer for the ported pathing engine, drawn with VeinForge's render stack
 * ([VFRenderLayers] ribbon quads + vanilla line/box render types).
 *
 * Entry point: [renderInWorld]. It is self-contained — it builds its own camera-relative
 * [PoseStack] and pulls the [SubmitNodeCollector] from the [LevelRenderContext], so it does
 * NOT require [com.nekiplay.neopathfinder.util.RenderUtil.beginWorldRender] to be active.
 * Wire it inside the Fabric `LevelRenderEvents.COLLECT_SUBMITS` hook, e.g.:
 *
 * ```java
 * LevelRenderEvents.COLLECT_SUBMITS.register(context -> {
 *     if (mc.level == null || mc.player == null) return;
 *     PathingRenderer.renderInWorld(context);
 * });
 * ```
 *
 * Layers implemented: coarse route, certified trajectory (executed behind / ahead),
 * Layers: coarse route, certified trajectory (executed behind / ahead), live trail, goal
 * marker, jump ticks, block-use markers, splice marks, live improvement diffs, planning
 * candidates/attempts, plan graph (junctions + pace-coloured spans), search tree and the
 * planner's coarse graph. Widths are lambda pixel-ish units scaled by [WIDTH_SCALE]; the
 * support-surface Y offset and per-segment ahead fade are simplified out.
 */
object PathingRenderer : Loadable {

	private val mc: Minecraft = Minecraft.getInstance()

	/** Draw the current path overlay. Call once per frame from the level-render submit hook. */
	@JvmStatic
	fun renderInWorld(context: LevelRenderContext) {
		val config = PathingService.renderConfig
		if (!config.enabled) return
		if (mc.level == null || mc.player == null) return

		val telemetry = PathingService.telemetry
		val path = telemetry.published
		if (path == null && telemetry.trail.isEmpty()) return

		val collector = context.submitNodeCollector()
		val pose = PoseStack()
		val cam = mc.gameRenderer.mainCamera().position()
		pose.translate(-cam.x, -cam.y, -cam.z)

		val canvas = Canvas(collector, pose, cam, config)
		if (config.renderCoarseRoute) path?.route?.let { canvas.coarseRoute(it, path) }
		if (path != null && config.renderTrajectory) canvas.trajectory(path)
		if (config.renderTrail) canvas.trail(telemetry.trail)
		if (config.renderGoal) canvas.goal(path)

		// Live planner debug layers read the same channel lambda's renderer used.
		PlanningDebugChannel.treeWanted = config.renderSearchTree
		PlanningDebugChannel.graphWanted = config.renderGraph

		if (path != null && config.renderUseMarkers) canvas.useMarkers(path)
		if (path != null && config.renderSplices) canvas.splices(path)
		if (path != null && config.renderPlanGraph) canvas.planGraph(path)
		if (config.renderImprovements) canvas.improvements(PlanningDebugChannel.improvements)
		if (config.renderCandidates) canvas.candidates(PlanningDebugChannel.candidateLines)
		if (config.renderPlanning) canvas.attempts(PlanningDebugChannel.attempts)
		if (config.renderSearchTree) canvas.searchTree(PlanningDebugChannel.tree)
		if (config.renderGraph) canvas.graph(PlanningDebugChannel.graph)
	}

	private class Canvas(
		val collector: SubmitNodeCollector,
		val pose: PoseStack,
		val cam: Vec3,
		val config: PathingRenderConfig,
	) {
		val seeThrough: Boolean = !config.depthTest

		/* ----------------------------- layers ----------------------------- */

		fun coarseRoute(route: CoarseRoutePlan, path: PublishedPath?) {
			val widthPx = config.coarseWidth * WIDTH_SCALE
			val edges = route.edges
			val truncated = path != null && route.goal != path.finalGoal
			for (i in edges.indices) {
				val edge = edges[i]
				val color = movementColor(edge.movement)
				val previous = edges.getOrNull(i - 1)
				if (previous == null || previous.movement != edge.movement) {
					point(stanceVec(edge.from, COARSE_Y), color, MOVEMENT_MARK)
				}
				val tail = truncated && i == edges.lastIndex
				val stroke = if (tail) scaleAlpha(color, 0.7) else color
				ribbon(listOf(stanceVec(edge.from, COARSE_Y), stanceVec(edge.to, COARSE_Y)), stroke, widthPx)
			}
		}

		fun trajectory(path: PublishedPath) {
			val plan = path.plan
			val frames = plan.frames
			if (frames.isEmpty()) return
			val cursor = ((PathingService.status as? PathingSession.State.Executing)?.frame ?: 0)
				.coerceIn(0, frames.size)
			val widthPx = config.trajectoryWidth * WIDTH_SCALE

			fun at(index: Int): Vec3 =
				(if (index < 0) plan.initialState.position else frames[index].state.position).add(0.0, TAPE_Y, 0.0)

			val here = cursor - 1
			val from = max(0, cursor - EXECUTED_TAIL_FRAMES) - 1
			if (here > from) {
				ribbon((from..here).map(::at), config.executedColor, widthPx * 0.5f)
			}
			if (here < frames.lastIndex) {
				val start = max(here, 0)
				val points = (start..frames.lastIndex).map(::at)
				val span = (frames.lastIndex - here).coerceAtLeast(1).toDouble()
				val colors = (start..frames.lastIndex).map { index ->
					val t = ((index - here) / span).coerceIn(0.0, 1.0)
					scaleAlpha(config.trajectoryColor, 1.0 - AHEAD_FADE * t)
				}
				ribbon(points, colors, widthPx)
			}

			if (config.renderJumpMarkers) {
				for (index in cursor until frames.size) {
					if (plan.tape[index].jump) {
						val pos = frames[index].state.position.add(0.0, TAPE_Y, 0.0)
						thinLine(pos, pos.add(0.0, JUMP_TICK_HEIGHT, 0.0), config.jumpMarkerColor)
						point(pos, config.jumpMarkerColor, 0.06)
					}
				}
			}

			val end = at(frames.lastIndex)
			val stopColor = if (path.partial) config.partialStopColor else config.stopColor
			box(AABB(end.x - 0.3, end.y - 0.05, end.z - 0.3, end.x + 0.3, end.y + 0.05, end.z + 0.3), stopColor, false)
		}

		fun trail(trail: List<Vec3>) {
			if (trail.size < 2) return
			val recent = trail.subList(max(0, trail.size - TRAIL_TAIL_POINTS), trail.size)
			ribbon(recent.map { it.add(0.0, TRAIL_Y, 0.0) }, config.trailColor, config.trailWidth * WIDTH_SCALE)
		}

		fun goal(path: PublishedPath?) {
			val goal = path?.finalGoal ?: return
			val at = stanceVec(goal, GOAL_Y)
			ribbonGradient(circle(at, 0.5, 48), List(49) { config.goalColor }, RING_WIDTH * WIDTH_SCALE)
			ribbonGradient(circle(at, 0.34, 48), List(49) { scaleAlpha(config.goalColor, 0.45) }, RING_WIDTH * WIDTH_SCALE * 2.0f / 3.0f)
			ribbonGradient(listOf(at, at.add(0.0, BEACON_HEIGHT, 0.0)), listOf(config.goalColor, withAlpha(config.goalColor, 0)), RING_WIDTH * WIDTH_SCALE)
			if (path.route.goal != goal) {
				point(stanceVec(path.route.goal, GOAL_Y), scaleAlpha(config.partialStopColor, 0.8), 0.2)
			}
		}

		fun useMarkers(path: PublishedPath) {
			val plan = path.plan
			val inputs = plan.tape.asList()
			val frames = plan.frames
			for (index in inputs.indices) {
				val use = inputs[index].use ?: continue
				val state = when {
					index <= 0 -> plan.initialState
					else -> frames.getOrNull(index - 1)?.state ?: plan.initialState
				}
				val eye = DoorRules.eye(state, plan.physicsProfile)
				val target = use.hit
				val color = config.useMarkerColor
				ribbonGradient(listOf(eye, target), listOf(scaleAlpha(color, 0.15), color), RING_WIDTH * WIDTH_SCALE * 2.0f / 3.0f)
				point(target, color, USE_MARK)
			}
			for (edit in plan.edits) {
				val cell = edit.cell
				for (bounds in cell.physics.rayShape.toAabbs()) {
					val world = bounds.move(cell.x.toDouble(), cell.y.toDouble(), cell.z.toDouble())
					box(world, scaleAlpha(config.useMarkerColor, 0.10), true)
					box(world, config.useMarkerColor, false)
				}
			}
		}

		fun splices(path: PublishedPath) {
			val frames = path.plan.frames
			for (frame in path.spliceFrames) {
				val pos = (frames.getOrNull(frame)?.state?.position ?: continue).add(0.0, TAPE_Y, 0.0)
				box(AABB(pos.x - 0.18, pos.y - 0.02, pos.z - 0.18, pos.x + 0.18, pos.y + 0.02, pos.z + 0.18), config.spliceColor, true)
				box(AABB(pos.x - 0.18, pos.y - 0.02, pos.z - 0.18, pos.x + 0.18, pos.y + 0.02, pos.z + 0.18), config.spliceColor, false)
			}
		}

		fun planGraph(path: PublishedPath) {
			val plan = path.plan
			val widthPx = config.trajectoryWidth * WIDTH_SCALE * 2.0f / 3.0f
			val cursor = ((PathingService.status as? PathingSession.State.Executing)?.frame ?: 0)
			val from = max(0, cursor - EXECUTED_TAIL_FRAMES)
			if (from == 0) point(plan.initialState.position.add(0.0, PLAN_GRAPH_Y, 0.0), config.junctionColor, junctionRadius(config.junctionSize))
			for (segment in plan.segments) {
				if (segment.endFrame <= from) continue
				val points = ArrayList<Vec3>(segment.frameCount + 1)
				points += segment.entry.position.add(0.0, PLAN_GRAPH_Y, 0.0)
				for (frame in segment.startFrame until segment.endFrame) {
					plan.frames.getOrNull(frame)?.let { points += it.state.position.add(0.0, PLAN_GRAPH_Y, 0.0) }
				}
				if (points.size >= 2) {
					val span = horizontal(segment.entry.position, segment.exit.position)
					val pace = if (span > 0.05) segment.frameCount / span else PACE_SLOW
					val color = if (config.renderPlanGraphPace) paceColor(pace) else config.trajectoryColor
					ribbon(points, color, widthPx)
				}
				val settled = segment.settledExit
				val junction = if (settled) config.junctionColor else config.unsettledJunctionColor
				point(segment.exit.position.add(0.0, PLAN_GRAPH_Y, 0.0), junction, junctionRadius(config.junctionSize * if (settled) 1.0 else 0.7))
			}
		}

		fun improvements(diffs: List<com.nekiplay.neopathfinder.pathing.debug.ImprovementDiff>) {
			for ((age, diff) in diffs.withIndex()) {
				val oldest = age == 0 && diffs.size > 1
				val removed = if (oldest) config.improvementOldestRemovedColor else config.improvementRemovedColor
				for (line in diff.removed) ribbon(offsetAll(line, PLAN_GRAPH_Y), removed, WIDTH_SCALE * 3.0f)
				for (line in diff.added) ribbon(offsetAll(line, PLAN_GRAPH_Y), config.improvementAddedColor, WIDTH_SCALE * 3.0f)
			}
		}

		fun candidates(lines: List<com.nekiplay.neopathfinder.pathing.search.CandidatePath>) {
			for (candidate in lines) {
				val color = if (candidate.best) config.bestCandidateColor else config.candidateColor
				ribbon(offsetAll(candidate.points, CANDIDATE_Y), color, WIDTH_SCALE * 2.0f)
			}
		}

		fun attempts(list: List<PlanningDebugChannel.Attempt>) {
			for (attempt in list) {
				val color = if (attempt.certified) config.attemptColor else config.rejectColor
				ribbon(offsetAll(attempt.points, ATTEMPT_Y), color, WIDTH_SCALE * 1.5f)
			}
		}

		fun searchTree(view: com.nekiplay.neopathfinder.pathing.search.SearchTreeView?) {
			if (view == null) return
			val widthPx = config.searchTreeWidth * WIDTH_SCALE
			for (edge in view.edges) {
				ribbon(listOf(edge.from.add(0.0, TREE_Y, 0.0), edge.to.add(0.0, TREE_Y, 0.0)), config.spineColor, widthPx)
			}
			if (!config.renderSearchTreeNodes) return
			for (node in view.nodes) {
				val color = when (node.role) {
					SearchNodeRole.BEST -> config.treeBestColor
					SearchNodeRole.OPEN -> config.treeOpenColor
					SearchNodeRole.PARKED -> config.treeParkedColor
					SearchNodeRole.SPENT -> config.treeSpentColor
					SearchNodeRole.INTERIOR -> config.treeInteriorColor
					SearchNodeRole.SPINE -> config.spineColor
				}
				point(node.position.add(0.0, TREE_Y, 0.0), color, (config.searchTreeNodeSize * 0.1).coerceAtLeast(0.03))
			}
		}

		fun graph(sample: PlanningDebugChannel.GraphSample?) {
			if (sample == null) return
			val widthPx = config.graphEdgeWidth * WIDTH_SCALE
			val span = (sample.dearest - sample.cheapest).coerceAtLeast(1.0E-6)
			if (config.renderGraphEdges) {
				for (edge in sample.edges) {
					val t = ((edge.cost - sample.cheapest) / span).coerceIn(0.0, 1.0)
					val color = if (edge.policy) config.graphFrontierColor else mix(config.graphNearColor, config.graphFarColor, t)
					ribbon(listOf(edge.from.add(0.0, GRAPH_Y, 0.0), edge.to.add(0.0, GRAPH_Y, 0.0)), scaleAlpha(color, 0.7), widthPx)
				}
			}
			if (!config.renderGraphCells) return
			val size = (config.graphNodeSize * 0.1).coerceAtLeast(0.04)
			for (node in sample.nodes) {
				val color = when {
					node.anchor -> config.graphAnchorColor
					node.frontier && config.renderGraphFrontier -> config.graphFrontierColor
					node.cost >= Double.MAX_VALUE -> config.graphUnreachableColor
					else -> mix(config.graphNearColor, config.graphFarColor, ((node.cost - sample.cheapest) / span).coerceIn(0.0, 1.0))
				}
				point(node.pos.add(0.0, GRAPH_Y, 0.0), color, size)
			}
		}

		/* --------------------------- primitives --------------------------- */

		private fun ribbon(points: List<Vec3>, color: Color, widthPx: Float) {
			if (points.size < 2) return
			val half = halfWidth(points.first(), points.last(), widthPx)
			submitRibbon(points, color, half, VFRenderLayers.QUADS_DEPTH)
			if (seeThrough) {
				val haloAlpha = min(255, max(120, min(color.alpha, 190)))
				submitRibbon(points, withAlpha(color, haloAlpha), half * 3.0f, VFRenderLayers.QUADS_NO_DEPTH)
			}
		}

		private fun thinLine(start: Vec3, end: Vec3, color: Color) {
			val thin = withAlpha(color, min(255, max(color.alpha, 185)))
			submitLine(start, end, thin, RenderTypes.linesTranslucent())
			if (seeThrough) submitLine(start, end, thin, RenderTypes.lines())
		}

		private fun point(vec: Vec3, color: Color, size: Double) {
			box(AABB(vec.x - size, vec.y - size, vec.z - size, vec.x + size, vec.y + size, vec.z + size), color, true)
		}

		private fun box(box: AABB, color: Color, filled: Boolean) {
			val r = color.red; val g = color.green; val b = color.blue; val a = color.alpha
			val layer = if (filled) RenderTypes.debugFilledBox() else RenderTypes.lines()
			collector.submitCustomGeometry(pose, layer) { p, c ->
				if (filled) filledBox(c, p, box, r, g, b, a) else outlineBox(c, p, box, r, g, b, a)
			}
		}

		private fun submitLine(start: Vec3, end: Vec3, color: Color, layer: RenderType) {
			val r = color.red; val g = color.green; val b = color.blue; val a = color.alpha
			collector.submitCustomGeometry(pose, layer) { p, c ->
				c.addVertex(p, start.x.toFloat(), start.y.toFloat(), start.z.toFloat())
					.setColor(r, g, b, a).setNormal(p, 0f, 1f, 0f).setLineWidth(LINE_WIDTH)
				c.addVertex(p, end.x.toFloat(), end.y.toFloat(), end.z.toFloat())
					.setColor(r, g, b, a).setNormal(p, 0f, 1f, 0f).setLineWidth(LINE_WIDTH)
			}
		}

		private fun ribbon(points: List<Vec3>, colors: List<Color>, widthPx: Float) {
			if (points.size < 2) return
			val half = halfWidth(points.first(), points.last(), widthPx)
			submitRibbon(points, colors.firstOrNull() ?: Color.WHITE, half, VFRenderLayers.QUADS_DEPTH, colors)
			if (seeThrough) {
				val halo = colors.map { withAlpha(it, min(255, max(120, min(it.alpha, 190)))) }
				submitRibbon(points, halo.first(), half * 3.0f, VFRenderLayers.QUADS_NO_DEPTH, halo)
			}
		}

		private fun ribbonGradient(points: List<Vec3>, colors: List<Color>, widthPx: Float) {
			if (points.size < 2) return
			val half = halfWidth(points.first(), points.last(), widthPx)
			submitRibbon(points, colors.firstOrNull() ?: Color.WHITE, half, VFRenderLayers.QUADS_DEPTH, colors)
		}

		private fun vertex(c: VertexConsumer, p: PoseStack.Pose, at: Vec3, color: Color) {
			c.addVertex(p, at.x.toFloat(), at.y.toFloat(), at.z.toFloat())
				.setColor(color.red, color.green, color.blue, color.alpha)
		}

		private fun circle(center: Vec3, radius: Double, segments: Int): List<Vec3> =
			(0..segments).map { index ->
				val angle = index.toDouble() / segments * Math.PI * 2.0
				center.add(kotlin.math.cos(angle) * radius, 0.0, kotlin.math.sin(angle) * radius)
			}

		private fun junctionRadius(size: Double): Double = (size * 0.5).coerceAtLeast(0.06)

		private fun submitRibbon(
			points: List<Vec3>,
			color: Color,
			halfWidth: Float,
			layer: RenderType,
			colors: List<Color>? = null,
		) {
			if (points.size < 2) return
			collector.submitCustomGeometry(pose, layer) { p, c ->
				var prevLeft: Vec3? = null
				var prevRight: Vec3? = null
				for (i in points.indices) {
					val pt = points[i]
					val pPrev = if (i == 0) pt else points[i - 1]
					val pNext = if (i == points.size - 1) pt else points[i + 1]
					val dirPrev = pt.subtract(pPrev)
					val dirNext = pNext.subtract(pt)
					var dirA = if (dirPrev.lengthSqr() < 1.0E-6) dirNext else dirPrev
					var dirB = if (dirNext.lengthSqr() < 1.0E-6) dirPrev else dirNext
					if (dirA.lengthSqr() < 1.0E-6) continue
					dirA = dirA.normalize()
					dirB = if (dirB.lengthSqr() < 1.0E-6) dirA else dirB.normalize()
					var view = cam.subtract(pt)
					view = if (view.lengthSqr() < 1.0E-6) Vec3(0.0, 1.0, 0.0) else view.normalize()
					val perpA = safePerp(dirA, view)
					val perpB = safePerp(dirB, view)
					var miter = perpA.add(perpB)
					if (miter.lengthSqr() < 1.0E-6) miter = perpB
					miter = miter.normalize()
					var denom = miter.dot(perpA)
					if (abs(denom) < 0.2) denom = if (denom < 0) -0.2 else 0.2
					var miterScale = halfWidth / denom
					val maxScale = halfWidth * 4.0
					if (miterScale > maxScale) miterScale = maxScale
					if (miterScale < -maxScale) miterScale = -maxScale
					val offset = miter.scale(miterScale)
					val left = pt.add(offset)
					val right = pt.subtract(offset)
					val pl = prevLeft; val pr = prevRight
					if (pl != null && pr != null) {
						val prevColor = colors?.getOrNull(i - 1) ?: color
						val thisColor = colors?.getOrNull(i) ?: color
						vertex(c, p, pl, prevColor)
						vertex(c, p, pr, prevColor)
						vertex(c, p, right, thisColor)
						vertex(c, p, left, thisColor)
					}
					prevLeft = left; prevRight = right
				}
			}
		}

		private fun safePerp(direction: Vec3, view: Vec3): Vec3 {
			var perp = direction.cross(view)
			if (perp.lengthSqr() < 1.0E-8) {
				perp = direction.cross(Vec3(0.0, 1.0, 0.0))
				if (perp.lengthSqr() < 1.0E-8) perp = direction.cross(Vec3(1.0, 0.0, 0.0))
			}
			if (perp.lengthSqr() < 1.0E-8) return Vec3(0.0, 1.0, 0.0)
			return perp.normalize()
		}

		private fun halfWidth(a: Vec3, b: Vec3, px: Float): Float {
			val mid = a.add(b).scale(0.5)
			val dist = cam.distanceTo(mid)
			val half = (max(0.0f, px) * unitsPerPixel(dist) * 0.5).toFloat()
			return half.coerceIn(MIN_HALF, MAX_HALF)
		}

		private fun unitsPerPixel(distance: Double): Double {
			val fbH = mc.window.height
			if (fbH <= 0) return 0.01
			val fovRad = Math.toRadians(mc.options.fov().get().toDouble())
			val scale = 1.35
			return (2.0 * distance * tan(fovRad * 0.5) / fbH) * scale
		}

		private fun filledBox(c: VertexConsumer, p: PoseStack.Pose, box: AABB, r: Int, g: Int, b: Int, a: Int) {
			val x0 = box.minX; val y0 = box.minY; val z0 = box.minZ
			val x1 = box.maxX; val y1 = box.maxY; val z1 = box.maxZ
			quad(c, p, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, r, g, b, a)
			quad(c, p, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, r, g, b, a)
			quad(c, p, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0, r, g, b, a)
			quad(c, p, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, r, g, b, a)
			quad(c, p, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, r, g, b, a)
			quad(c, p, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1, r, g, b, a)
		}

		private fun outlineBox(c: VertexConsumer, p: PoseStack.Pose, box: AABB, r: Int, g: Int, b: Int, a: Int) {
			val x0 = box.minX; val y0 = box.minY; val z0 = box.minZ
			val x1 = box.maxX; val y1 = box.maxY; val z1 = box.maxZ
			line(c, p, x0, y0, z0, x1, y0, z0, r, g, b, a)
			line(c, p, x1, y0, z0, x1, y0, z1, r, g, b, a)
			line(c, p, x1, y0, z1, x0, y0, z1, r, g, b, a)
			line(c, p, x0, y0, z1, x0, y0, z0, r, g, b, a)
			line(c, p, x0, y1, z0, x1, y1, z0, r, g, b, a)
			line(c, p, x1, y1, z0, x1, y1, z1, r, g, b, a)
			line(c, p, x1, y1, z1, x0, y1, z1, r, g, b, a)
			line(c, p, x0, y1, z1, x0, y1, z0, r, g, b, a)
			line(c, p, x0, y0, z0, x0, y1, z0, r, g, b, a)
			line(c, p, x1, y0, z0, x1, y1, z0, r, g, b, a)
			line(c, p, x1, y0, z1, x1, y1, z1, r, g, b, a)
			line(c, p, x0, y0, z1, x0, y1, z1, r, g, b, a)
		}

		private fun quad(
			c: VertexConsumer, p: PoseStack.Pose,
			x1: Double, y1: Double, z1: Double, x2: Double, y2: Double, z2: Double,
			x3: Double, y3: Double, z3: Double, x4: Double, y4: Double, z4: Double,
			r: Int, g: Int, b: Int, a: Int,
		) {
			c.addVertex(p, x1.toFloat(), y1.toFloat(), z1.toFloat()).setColor(r, g, b, a)
			c.addVertex(p, x2.toFloat(), y2.toFloat(), z2.toFloat()).setColor(r, g, b, a)
			c.addVertex(p, x3.toFloat(), y3.toFloat(), z3.toFloat()).setColor(r, g, b, a)
			c.addVertex(p, x4.toFloat(), y4.toFloat(), z4.toFloat()).setColor(r, g, b, a)
		}

		private fun line(
			c: VertexConsumer, p: PoseStack.Pose,
			x1: Double, y1: Double, z1: Double, x2: Double, y2: Double, z2: Double,
			r: Int, g: Int, b: Int, a: Int,
		) {
			c.addVertex(p, x1.toFloat(), y1.toFloat(), z1.toFloat()).setColor(r, g, b, a).setNormal(p, 0f, 1f, 0f).setLineWidth(LINE_WIDTH)
			c.addVertex(p, x2.toFloat(), y2.toFloat(), z2.toFloat()).setColor(r, g, b, a).setNormal(p, 0f, 1f, 0f).setLineWidth(LINE_WIDTH)
		}

		private fun movementColor(movement: MovementId): Color = when (movement) {
			MovementId.WALK -> config.walkColor
			MovementId.STEP_UP -> config.stepUpColor
			MovementId.WALK_OFF -> config.walkOffColor
			MovementId.DROP -> config.dropColor
			MovementId.JUMP, MovementId.NEO -> config.jumpColor
			MovementId.BOUNCE -> config.bounceColor
			MovementId.CLIMB, MovementId.LADDER_CATCH -> config.climbColor
			MovementId.SWIM, MovementId.ENTER_WATER, MovementId.EXIT_WATER -> config.swimColor
			else -> config.unknownMovementColor
		}

		private fun stanceVec(stance: Stance, yOffset: Double): Vec3 =
			Vec3(stance.x + 0.5, stance.y + yOffset, stance.z + 0.5)

		private fun withAlpha(color: Color, alpha: Int): Color =
			Color(color.red, color.green, color.blue, alpha.coerceIn(0, 255))

		private fun scaleAlpha(color: Color, factor: Double): Color =
			withAlpha(color, (color.alpha * factor).toInt())

		private fun mix(from: Color, to: Color, t: Double): Color {
			val k = t.coerceIn(0.0, 1.0)
			return Color(
				(from.red + (to.red - from.red) * k).toInt(),
				(from.green + (to.green - from.green) * k).toInt(),
				(from.blue + (to.blue - from.blue) * k).toInt(),
				(from.alpha + (to.alpha - from.alpha) * k).toInt(),
			)
		}

		/** Fast segments (few frames per block) get [PathingRenderConfig.segmentFastColor]. */
		private fun paceColor(framesPerBlock: Double): Color {
			val t = ((framesPerBlock - PACE_FAST) / (PACE_SLOW - PACE_FAST)).coerceIn(0.0, 1.0)
			return mix(config.segmentFastColor, config.segmentSlowColor, t)
		}

		private fun offsetAll(points: List<Vec3>, yOffset: Double): List<Vec3> =
			points.map { it.add(0.0, yOffset, 0.0) }

		private fun horizontal(a: Vec3, b: Vec3): Double {
			val dx = a.x - b.x
			val dz = a.z - b.z
			return kotlin.math.sqrt(dx * dx + dz * dz)
		}
	}

	private const val WIDTH_SCALE = 0.1f
	private const val MIN_HALF = 0.005f
	private const val MAX_HALF = 0.10f
	private const val LINE_WIDTH = 2.0f

	private const val EXECUTED_TAIL_FRAMES = 400
	private const val TRAIL_TAIL_POINTS = 400

	private const val MOVEMENT_MARK = 0.2
	private const val JUMP_TICK_HEIGHT = 0.4
	private const val BEACON_HEIGHT = 6.0

	private const val COARSE_Y = 0.07
	private const val TAPE_Y = 0.11
	private const val TRAIL_Y = 0.13
	private const val GOAL_Y = 0.03
	private const val USE_MARK = 0.12
	private const val PLAN_GRAPH_Y = 0.05
	private const val CANDIDATE_Y = 0.09
	private const val ATTEMPT_Y = 0.15
	private const val TREE_Y = 0.17
	private const val GRAPH_Y = 0.19

	private const val AHEAD_FADE = 0.5
	private const val RING_WIDTH = 14

	/** Frames per block at a flat sprint (fast) and at a crawl (slow). */
	private const val PACE_FAST = 2.5
	private const val PACE_SLOW = 9.0
}