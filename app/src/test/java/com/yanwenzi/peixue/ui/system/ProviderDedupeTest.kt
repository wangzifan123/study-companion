package com.yanwenzi.peixue.ui.system

import com.yanwenzi.peixue.data.fake.FakeAppContainer
import com.yanwenzi.peixue.domain.model.ApiSettings
import com.yanwenzi.peixue.ui.viewmodel.ModelSettingsViewModel
import com.yanwenzi.peixue.ui.viewmodel.OnboardingViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class ProviderDedupeTest {

    private val scheduler = TestCoroutineScheduler()
    private val mainDispatcher = UnconfinedTestDispatcher(scheduler)

    @Before
    fun setUp() {
        Dispatchers.setMain(mainDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `providerUrlKey treats v1 variants and trailing slashes as the same endpoint`() {
        assertEquals("https://api.deepseek.com", providerUrlKey("https://api.deepseek.com/v1"))
        assertEquals("https://api.deepseek.com", providerUrlKey("https://api.deepseek.com"))
        assertEquals("https://api.deepseek.com", providerUrlKey("  https://API.DeepSeek.com/v1/  "))
        assertEquals("https://api.deepseek.com", providerUrlKey("https://api.deepseek.com/v1/"))
        assertEquals("https://dashscope.aliyuncs.com/compatible-mode", providerUrlKey("https://dashscope.aliyuncs.com/compatible-mode/v1"))
        assertEquals("https://open.bigmodel.cn/api/paas/v4", providerUrlKey("https://open.bigmodel.cn/api/paas/v4"))
        assertEquals("http://10.0.2.2:11434", providerUrlKey("http://10.0.2.2:11434/v1"))
        assertEquals("", providerUrlKey("  "))
    }

    @Test
    fun `dedupe keeps the keyed enabled provider and merges fields from duplicates`() {
        val state = ProviderState(
            providers = listOf(
                ApiProvider(
                    id = "bare",
                    name = "api.deepseek.com",
                    baseUrl = "https://api.deepseek.com",
                    apiKey = "",
                    model = "",
                ),
                ApiProvider(
                    id = "good",
                    name = "DeepSeek",
                    baseUrl = "https://api.deepseek.com/v1",
                    apiKey = "sk-test",
                    models = listOf("deepseek-chat", "deepseek-reasoner"),
                    model = "deepseek-chat",
                    visionModel = null,
                ),
                ApiProvider(
                    id = "extra",
                    name = "DeepSeek",
                    baseUrl = "https://api.deepseek.com/v1/",
                    apiKey = "sk-test",
                    model = "deepseek-chat",
                    visionModel = "deepseek-vl",
                ),
            ),
            activeId = "good",
        )

        val cleaned = dedupeProviders(state)

        assertEquals(1, cleaned.providers.size)
        val kept = cleaned.providers.single()
        assertEquals("good", kept.id)
        assertEquals("good", cleaned.activeId)
        assertEquals("DeepSeek", kept.name)
        assertEquals("sk-test", kept.apiKey)
        assertEquals("deepseek-vl", kept.visionModel)
        assertEquals(listOf("deepseek-chat", "deepseek-reasoner"), kept.models)
    }

    @Test
    fun `dedupe remaps activeId pointing at a dropped duplicate`() {
        val state = ProviderState(
            providers = listOf(
                ApiProvider(id = "keyless", name = "DeepSeek", baseUrl = "https://api.deepseek.com/v1"),
                ApiProvider(
                    id = "keyed",
                    name = "DeepSeek",
                    baseUrl = "https://api.deepseek.com/v1/",
                    apiKey = "sk-test",
                    model = "deepseek-chat",
                ),
            ),
            activeId = "keyless",
        )

        val cleaned = dedupeProviders(state)

        assertEquals(1, cleaned.providers.size)
        assertEquals("keyed", cleaned.providers.single().id)
        assertEquals("keyed", cleaned.activeId)
    }

    @Test
    fun `model settings dedupes legacy duplicates on load and never starts in loading state`() = runTest(mainDispatcher) {
        val container = FakeAppContainer(today = LocalDate.now(), now = Instant.now())
        val store = InMemoryProviderStore(
            ProviderState(
                providers = listOf(
                    ApiProvider(
                        id = "bare",
                        name = "api.deepseek.com",
                        baseUrl = "https://api.deepseek.com",
                        apiKey = "",
                        model = "",
                    ),
                    ApiProvider(
                        id = "good",
                        name = "DeepSeek",
                        baseUrl = "https://api.deepseek.com/v1",
                        apiKey = "sk-test",
                        models = listOf("deepseek-chat"),
                        model = "deepseek-chat",
                    ),
                ),
                activeId = "good",
            ),
        )
        val viewModel = ModelSettingsViewModel(container.repositories, store)
        assertFalse(viewModel.state.value.isLoading)

        val loaded = viewModel.state.first { it.isLoaded && it.providers.size == 1 }
        assertEquals("good", loaded.providers.single().id)
        assertEquals("good", loaded.activeId)
        advanceUntilIdle()
        assertEquals(1, store.current().providers.size)
    }

    @Test
    fun `onboarding persists the same provider when leaving step one and finishing`() = runTest(mainDispatcher) {
        val container = FakeAppContainer(today = LocalDate.now(), now = Instant.now(), onboardingCompleted = false)
        val store = InMemoryProviderStore()
        val viewModel = OnboardingViewModel(container.repositories, null, store)

        val start = viewModel.state.first { !it.isLoading }
        assertTrue(start.personas.isNotEmpty())
        viewModel.updateApi(
            ApiSettings(
                baseUrl = "https://api.deepseek.com",
                apiKey = "sk-test",
                model = "deepseek-chat",
            ),
        )
        viewModel.next()
        advanceUntilIdle()
        val firstId = store.current().providers.single().id

        var done = false
        viewModel.finish { done = true }
        advanceUntilIdle()

        assertTrue(done)
        val providers = store.current().providers
        assertEquals(1, providers.size)
        assertEquals(firstId, providers.single().id)
        assertEquals("sk-test", providers.single().apiKey)
        assertEquals("DeepSeek", providers.single().name)
    }
}
