package com.nekiplay.neopathfinder.pathing.search

import com.nekiplay.neopathfinder.pathing.actions.TrajectoryDecision
import com.nekiplay.neopathfinder.pathing.core.MovementId
import com.nekiplay.neopathfinder.pathing.core.PathingSection
import com.nekiplay.neopathfinder.pathing.core.Stance
import com.nekiplay.neopathfinder.pathing.rollout.TrajectoryDiagnostic
import com.nekiplay.neopathfinder.pathing.rollout.TrajectoryRollout
import net.minecraft.world.phys.Vec3
import java.util.*

class CandidatePath(val points: List<Vec3>, val best: Boolean)

enum class SearchNodeRole { SPINE, BEST, OPEN, PARKED, SPENT, INTERIOR }

class SearchTreeNode(val position: Vec3, val role: SearchNodeRole)

class SearchTreeEdge(
	val from: Vec3,
	val to: Vec3,
	val role: SearchNodeRole,
	val trace: List<Vec3>,
)

class SearchTreeView(
	val nodes: List<SearchTreeNode>,
	val edges: List<SearchTreeEdge>,
)

interface SearchProbe {
	val candidatesEnabled: Boolean get() = false

	val treeEnabled: Boolean get() = false

	fun tree(view: SearchTreeView) {}

	fun stats(view: SearchStats) {}

	fun expansion(from: Stance, action: TrajectoryDecision, diagnostic: TrajectoryDiagnostic?) {}

	fun attempt(rollout: TrajectoryRollout, certified: Boolean, diagnostic: TrajectoryDiagnostic?) {}

	fun blocked(
		frame: Int,
		section: PathingSection,
		loadable: Boolean,
		stance: Stance,
		movement: MovementId,
	) {
	}

	fun candidates(lines: List<CandidatePath>) {}

	companion object {
		val NONE: SearchProbe = object : SearchProbe {}
	}
}

internal fun searchTree(
	spent: List<ValueAnchor>,
	parked: List<Frontier.OpenEntry>,
	open: List<Frontier.OpenEntry>,
	best: ValueAnchor?,
	published: ValueAnchor?,
): SearchTreeView {
	val roles = HashMap<ValueAnchor, SearchNodeRole>()
	fun claim(anchor: ValueAnchor, role: SearchNodeRole) {
		val existing = roles[anchor]
		if (existing == null || role < existing) roles[anchor] = role
	}

	fun claimChain(leaf: ValueAnchor?, role: SearchNodeRole) {
		var node = leaf
		while (node != null && roles.size < MAX_TREE_NODES) {
			if (role == SearchNodeRole.INTERIOR && node in roles) return
			claim(node, role)
			node = node.parent
		}
	}

	spent.forEach { claim(it, SearchNodeRole.SPENT) }
	parked.forEach { claim(it.anchor, SearchNodeRole.PARKED) }
	open.forEach { claim(it.anchor, SearchNodeRole.OPEN) }
	roles.keys.toList().forEach { claimChain(it.parent, SearchNodeRole.INTERIOR) }
	claimChain(best, SearchNodeRole.BEST)
	claimChain(published, SearchNodeRole.SPINE)

	val nodes = ArrayList<SearchTreeNode>(roles.size)
	val edges = ArrayList<SearchTreeEdge>(roles.size)
	roles.forEach { (anchor, role) ->
		nodes += SearchTreeNode(anchor.state.position, role)
		val parent = anchor.parent ?: return@forEach
		if (parent !in roles) return@forEach
		edges += SearchTreeEdge(parent.state.position, anchor.state.position, role, anchor.trace)
	}
	return SearchTreeView(nodes, edges)
}

private const val MAX_TREE_NODES = 4096

internal fun candidatePaths(pool: List<Frontier.OpenEntry>, tip: ValueAnchor?): List<CandidatePath> {
	val shown = ArrayList<Frontier.OpenEntry>(MAX_SHOWN_CANDIDATES + 1)
	for (entry in pool) {
		var at = shown.size
		while (at > 0 && entry.order.compareTo(shown[at - 1].order) < 0) at--
		if (at == MAX_SHOWN_CANDIDATES) continue
		shown.add(at, entry)
		if (shown.size > MAX_SHOWN_CANDIDATES) shown.removeAt(MAX_SHOWN_CANDIDATES)
	}
	val spine = Collections.newSetFromMap(IdentityHashMap<ValueAnchor, Boolean>())
	var unwalked = tip
	return shown.map { entry ->
		val branch = ArrayList<ValueAnchor>()
		var node: ValueAnchor? = entry.anchor
		while (node != null) {
			while (unwalked != null && unwalked.elapsed >= node.elapsed) {
				spine += unwalked
				unwalked = unwalked.parent
			}
			if (node in spine) break
			branch += node
			node = node.parent
		}
		val points = ArrayList<Vec3>()
		node?.let { points += it.state.position }
		for (index in branch.indices.reversed()) {
			points += branch[index].trace
			points += branch[index].state.position
		}
		CandidatePath(points, entry === shown.first())
	}
}

private const val MAX_SHOWN_CANDIDATES = 12
