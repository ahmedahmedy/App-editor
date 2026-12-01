package com.example

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.editor.ui.EditorScreen
import com.example.editor.ui.ProjectsHomeScreen
import com.example.photo.PhotoEditorScreen
import com.example.ui.theme.CutFrameTheme

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
    )
    setContent {
      CutFrameTheme {
        CutFrameNavHost()
      }
    }
  }
}

@Composable
private fun CutFrameNavHost() {
  val navController = rememberNavController()

  NavHost(
    navController = navController,
    startDestination = "projects",
  ) {
    composable("projects") {
      ProjectsHomeScreen(
        onOpenVideoProject = { projectId, initialTool ->
          val encodedTool = Uri.encode(initialTool)
          navController.navigate("editor/$projectId?tool=$encodedTool")
        },
        onOpenPhotoEditor = { projectId, imageUri, initialTab ->
          val encodedUri = Uri.encode(imageUri.orEmpty())
          val encodedTab = Uri.encode(initialTab)
          navController.navigate("photo/$projectId?uri=$encodedUri&tab=$encodedTab")
        },
      )
    }

    composable(
      route = "editor/{projectId}?tool={tool}",
      arguments = listOf(
        navArgument("projectId") { type = NavType.StringType },
        navArgument("tool") {
          type = NavType.StringType
          defaultValue = ""
        },
      ),
    ) { backStackEntry ->
      val projectId = backStackEntry.arguments?.getString("projectId").orEmpty()
      val initialTool = backStackEntry.arguments?.getString("tool").orEmpty()
      EditorScreen(
        projectId = projectId,
        initialTool = initialTool,
        onNavigateBack = { navController.popBackStack() },
      )
    }

    composable(
      route = "photo/{projectId}?uri={uri}&tab={tab}",
      arguments = listOf(
        navArgument("projectId") { type = NavType.StringType },
        navArgument("uri") {
          type = NavType.StringType
          defaultValue = ""
        },
        navArgument("tab") {
          type = NavType.StringType
          defaultValue = "retouch"
        },
      ),
    ) { backStackEntry ->
      val projectId = backStackEntry.arguments?.getString("projectId").orEmpty()
      val rawUri = backStackEntry.arguments?.getString("uri").orEmpty()
      val decodedUri = rawUri.takeIf { it.isNotBlank() }?.let { Uri.decode(it) }
      val tab = backStackEntry.arguments?.getString("tab").orEmpty()
      PhotoEditorScreen(
        projectId = projectId,
        initialUri = decodedUri,
        initialTab = tab,
        onNavigateBack = { navController.popBackStack() },
        onOpenVideoProject = { videoProjectId ->
          navController.navigate("editor/$videoProjectId?tool=") {
            popUpTo("projects")
          }
        },
      )
    }
  }
}
