package com.lambda.context

class AutomatedSafeContext(
	val context: SafeContext,
	val automated: Automated,
) : SafeContext by context, Automated by automated
