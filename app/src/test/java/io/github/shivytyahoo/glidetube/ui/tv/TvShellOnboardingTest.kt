package io.github.shivytyahoo.glidetube.ui.tv

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class TvShellOnboardingTest {
    @Test
    fun `fresh install shows onboarding before the graph starts`() {
        assertThat(
            tvOnboardingVisible(
                needsOnboarding = true,
                currentRoute = null,
                backStackRoutes = emptyList(),
            ),
        ).isTrue()
    }

    @Test
    fun `onboarding stays visible while it is the only destination`() {
        assertThat(
            tvOnboardingVisible(
                needsOnboarding = true,
                currentRoute = "onboarding",
                backStackRoutes = listOf(null, "onboarding"),
            ),
        ).isTrue()
    }

    @Test
    fun `restoring the shell over Home never recreates onboarding`() {
        assertThat(
            tvOnboardingVisible(
                needsOnboarding = true,
                currentRoute = null,
                backStackRoutes = listOf(null, "home"),
            ),
        ).isFalse()
    }

    @Test
    fun `completed onboarding never owns the shell again`() {
        assertThat(
            tvOnboardingVisible(
                needsOnboarding = false,
                currentRoute = null,
                backStackRoutes = emptyList(),
            ),
        ).isFalse()
    }
}
