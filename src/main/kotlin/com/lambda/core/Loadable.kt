package com.lambda.core

interface Loadable {
	fun load(): String? = null
	fun unload() {}
}
