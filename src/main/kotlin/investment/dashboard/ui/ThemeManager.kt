package investment.dashboard.ui

import javafx.scene.Scene
import javafx.stage.Stage

/**
 * Manages application theming across all windows and dialogs.
 *
 * Keeps track of the current theme and applies the appropriate stylesheet
 * to any scene, including dialog scenes which don't inherit from the main stage.
 */
object ThemeManager {

    private const val DARK_THEME = "/css/dark-theme.css"
    private const val LIGHT_THEME = "/css/light-theme.css"

    var isDark: Boolean = true
        private set

    private val listeners = mutableListOf<(Boolean) -> Unit>()

    fun toggle() {
        isDark = !isDark
        listeners.forEach { it(isDark) }
    }

    fun addListener(listener: (Boolean) -> Unit) {
        listeners.add(listener)
    }

    /** Returns the URL of the current theme stylesheet. */
    fun currentThemeUrl(): String? {
        val resource = if (isDark) DARK_THEME else LIGHT_THEME
        return ThemeManager::class.java.getResource(resource)?.toExternalForm()
    }

    /** Applies the current theme to the given scene. */
    fun applyTo(scene: Scene) {
        scene.stylesheets.clear()
        currentThemeUrl()?.let { scene.stylesheets.add(it) }
    }

    /**
     * Applies the current theme to a dialog's scene and makes the dialog stage
     * transparent so rounded corners render correctly.
     */
    fun styleDialog(dialog: javafx.scene.control.Dialog<*>) {
        val isHeadless = System.getProperty("testfx.headless") == "true"
        val dialogPane = dialog.dialogPane
        
        fun applyStyle(scene: Scene?) {
            scene?.let {
                applyTo(it)
                if (!isHeadless) {
                    try {
                        val stage = it.window as? Stage
                        stage?.initStyle(javafx.stage.StageStyle.TRANSPARENT)
                        it.fill = null
                    } catch (e: Exception) {
                        // Ignore — transparent not supported
                    }
                }
            }
        }

        applyStyle(dialogPane.scene)
        // Also listen for scene changes (dialog scene may not be available yet)
        dialogPane.sceneProperty().addListener { _, _, newScene ->
            applyStyle(newScene)
        }
        // Re-apply theme when it changes while dialog is open
        addListener { applyStyle(dialogPane.scene) }
    }
}
