package investment.dashboard.ui

import javafx.application.Application
import javafx.fxml.FXMLLoader
import javafx.scene.Parent
import javafx.scene.Scene
import javafx.stage.Stage

class InvestmentDashboardApp : Application() {

    override fun start(primaryStage: Stage) {
        val root = FXMLLoader.load<Parent>(javaClass.getResource("/ui/investment_dashboard.fxml"))

        val scene = Scene(root)

        primaryStage.scene = scene
        primaryStage.show()
    }
}