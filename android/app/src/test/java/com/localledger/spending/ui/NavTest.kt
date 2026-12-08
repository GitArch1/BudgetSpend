package com.localledger.spending.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class NavTest {
    @Test fun fourTabs() = assertEquals(listOf("Home", "Plan", "Insights", "Activity"), Tab.entries.map { it.label })
    @Test fun planTargetDefaults() = assertEquals(PlanTarget(PlanTab.Goals, goal = "Car"), PlanTarget(PlanTab.Goals, "Car"))
}
