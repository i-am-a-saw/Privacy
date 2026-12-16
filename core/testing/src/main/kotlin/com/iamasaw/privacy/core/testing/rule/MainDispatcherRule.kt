package com.iamasaw.privacy.core.testing.rule

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.TestWatcher
import org.junit.runner.Description

/** A JUnit rule that uses [testDispatcher] as [Dispatchers.Main] for each test and resets it afterward. */
@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule(
    val testDispatcher: TestDispatcher = UnconfinedTestDispatcher(),
) : TestWatcher() {
    /** Installs [testDispatcher] as [Dispatchers.Main] before the test runs. */
    override fun starting(description: Description) {
        Dispatchers.setMain(testDispatcher)
    }

    /** Resets [Dispatchers.Main] after the test finishes. */
    override fun finished(description: Description) {
        Dispatchers.resetMain()
    }
}
