package investment.dashboard.ui

import javafx.application.Application
import javafx.fxml.FXMLLoader
import javafx.scene.Parent
import javafx.scene.Scene
import javafx.scene.input.MouseEvent
import javafx.stage.Stage
import javafx.stage.StageStyle

class InvestmentDashboardApp : Application() {

    private var xOffset = 0.0
    private var yOffset = 0.0

    override fun start(primaryStage: Stage) {
        // Use transparent stage for custom chrome with rounded corners.
        // Skip in headless/test mode where transparent stages are not supported.
        val isHeadless = System.getProperty("testfx.headless") == "true"
        if (!isHeadless) {
            try {
                primaryStage.initStyle(StageStyle.TRANSPARENT)
            } catch (e: Exception) {
                // Fall back to decorated stage if transparent is not supported
            }
        }

        val root = FXMLLoader.load<Parent>(javaClass.getResource("/ui/investment_dashboard.fxml"))

        val scene = Scene(root)
        if (!isHeadless) {
            scene.fill = null // Transparent background for rounded corners
        }

        // Apply theme via ThemeManager
        ThemeManager.applyTo(scene)

        // Also listen for theme changes to re-apply
        ThemeManager.addListener { _ ->
            ThemeManager.applyTo(scene)
        }

        // Setup window dragging on the custom title bar
        setupWindowDrag(root, primaryStage)

        primaryStage.title = "Investment Dashboard"
        primaryStage.scene = scene
        primaryStage.show()
    }

    private fun setupWindowDrag(root: Parent, stage: Stage) {
        val titleBar = root.lookup("#custom_title_bar")
        if (titleBar != null) {
            titleBar.setOnMousePressed { event: MouseEvent ->
                xOffset = event.sceneX
                yOffset = event.sceneY
            }
            titleBar.setOnMouseDragged { event: MouseEvent ->
                stage.x = event.screenX - xOffset
                stage.y = event.screenY - yOffset
            }
        }
    }
}
