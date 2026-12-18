package investment.dashboard.ui

import javafx.scene.chart.LineChart
import javafx.scene.control.Button
import javafx.scene.control.Label
import javafx.scene.control.TextField
import javafx.scene.control.TreeView
import javafx.stage.Stage
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.testfx.framework.junit5.ApplicationTest
import org.testfx.util.WaitForAsyncUtils

/**
 * UI tests for the main window, driven by TestFX (headless via Monocle).
 */
class DashboardUiTest : ApplicationTest() {

    override fun start(stage: Stage) {
        InvestmentDashboardApp().start(stage)
    }

    @Test
    fun `window should show menu bar, toolbar, search field, chart and ready status`() {
        assertNotNull(lookup(".menu-bar").query())
        assertNotNull(lookup(".tool-bar").query())
        assertNotNull(lookup("#search_field").queryAs(TextField::class.java))
        assertNotNull(lookup("#investment_list").queryAs(TreeView::class.java))
        assertNotNull(lookup(".chart").queryAs(LineChart::class.java))
        assertNotNull(lookup("#btn_add_holder").queryAs(Button::class.java))
        assertNotNull(lookup("#btn_add_investment").queryAs(Button::class.java))
        assertNotNull(lookup("#btn_theme_toggle").queryAs(Button::class.java))
        assertEquals("Ready", lookup("#status_left").queryAs(Label::class.java).text)
    }

    @Test
    fun `adding a holder through the toolbar button should update the tree and the status bar`() {
        clickOn("#btn_add_holder")

        // The dialog is open: check its header and fill the name field
        assertEquals(
            "Create a new investment holder",
            lookup(".dialog-pane .header-panel .label").queryAs(Label::class.java).text
        )
        val nameField = lookup(".dialog-pane .text-field").queryAll<TextField>().first()
        interact { nameField.text = "PEA Test" }
        clickOn(lookup(".dialog-pane .button").queryAll<Button>().first { it.isDefaultButton })
        WaitForAsyncUtils.waitForFxEvents()

        val tree = lookup("#investment_list").queryAs(TreeView::class.java) as TreeView<TreeNode>
        assertEquals(1, tree.root.children.size)
        assertTrue(tree.root.children[0].value.toString().contains("PEA Test"))
        assertEquals("Added holder: PEA Test", lookup("#status_left").queryAs(Label::class.java).text)

        // Selecting the tree item shows its details
        clickOn(".tree-cell")
        WaitForAsyncUtils.waitForFxEvents()
        val detailTitle = lookup("#detail_title").queryAs(Label::class.java).text
        assertTrue(detailTitle.contains("PEA Test"), detailTitle)
    }

    @Test
    fun `search field should filter the investment tree`() {
        clickOn("#btn_add_holder")
        val nameField = lookup(".dialog-pane .text-field").queryAll<TextField>().first()
        interact { nameField.text = "PEA Test" }
        clickOn(lookup(".dialog-pane .button").queryAll<Button>().first { it.isDefaultButton })
        WaitForAsyncUtils.waitForFxEvents()

        val tree = lookup("#investment_list").queryAs(TreeView::class.java) as TreeView<TreeNode>
        assertEquals(1, tree.root.children.size)

        // A non-matching filter empties the tree
        clickOn("#search_field").write("zzz")
        WaitForAsyncUtils.waitForFxEvents()
        assertEquals(0, tree.root.children.size)

        // A matching filter brings the holder back
        clickOn("#search_field").eraseText(3).write("PEA")
        WaitForAsyncUtils.waitForFxEvents()
        assertEquals(1, tree.root.children.size)
    }

    @Test
    fun `cancelling the holder dialog should leave the portfolio empty`() {
        clickOn("#btn_add_holder")
        clickOn(lookup(".dialog-pane .button").queryAll<Button>().first { it.isCancelButton })
        WaitForAsyncUtils.waitForFxEvents()

        val tree = lookup("#investment_list").queryAs(TreeView::class.java) as TreeView<TreeNode>
        assertEquals(0, tree.root.children.size)
        assertEquals("Ready", lookup("#status_left").queryAs(Label::class.java).text)
    }

    @Test
    fun `theme toggle button should switch between dark and light themes`() {
        val toggleButton = lookup("#btn_theme_toggle").queryAs(Button::class.java)
        assertEquals("🌙 Dark", toggleButton.text)

        clickOn("#btn_theme_toggle")
        WaitForAsyncUtils.waitForFxEvents()
        assertEquals("☀️ Light", toggleButton.text)

        clickOn("#btn_theme_toggle")
        WaitForAsyncUtils.waitForFxEvents()
        assertEquals("🌙 Dark", toggleButton.text)
    }
}
