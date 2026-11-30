package com.ohyooo.waimeback

import org.junit.Test

class ModuleTest {
    @Test
    fun rulesAndLocales() = RulesTest.main(emptyArray())

    @Test
    fun inputConnectionBridge() = BridgeTest.main(emptyArray())
}
