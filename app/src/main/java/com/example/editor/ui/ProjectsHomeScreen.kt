package com.example.editor.ui

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.FaceRetouchingNatural
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.example.editor.model.AspectRatioOption
import com.example.editor.model.ExportResolution
import com.example.editor.model.TimelineProject
import com.example.editor.model.formatTimecode
import com.example.editor.viewmodel.ProjectsViewModel
import com.example.ui.theme.CoralAccent
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.EffectSky
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.SubtitleEmerald
import com.example.ui.theme.TimecodeTextStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class PendingPhotoTool(val tabName: String) {
  STUDIO("studio"),
  RETOUCH("retouch"),
  AI_BG("aibg"),
  FILTERS("filters"),
}

private enum class PendingVideoTool(val toolParam: String) {
  SPEED("speed"),
  CAPTIONS("captions"),
  FILTERS("filters"),
}

private enum class ProjectFilterKind {
  ALL,
  VIDEOS,
  PHOTOS,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectsHomeScreen(
  onOpenVideoProject: (projectId: String, initialTool: String) -> Unit,
  onOpenPhotoEditor: (projectId: String, imageUri: String?, initialTab: String) -> Unit,
  viewModel: ProjectsViewModel = viewModel(),
) {
  val context = androidx.compose.ui.platform.LocalContext.current
  val projects by viewModel.projects.collectAsStateWithLifecycle()
  val settings by viewModel.settings.collectAsStateWithLifecycle()
  val isPreparing by viewModel.isPreparingProject.collectAsStateWithLifecycle()

  var pendingPhotoTool by remember { mutableStateOf(PendingPhotoTool.RETOUCH) }
  var pendingVideoTool by remember { mutableStateOf(PendingVideoTool.SPEED) }

  var showSettingsSheet by remember { mutableStateOf(false) }
  var showAllProjectsSheet by remember { mutableStateOf(false) }
  var showFilterModeDialog by remember { mutableStateOf(false) }
  var renameTarget by remember { mutableStateOf<TimelineProject?>(null) }

  val launchSafely: (() -> Unit) -> Unit = { block ->
    runCatching(block).onFailure {
      Toast.makeText(context, "No media picker available on this device", Toast.LENGTH_SHORT).show()
    }
  }

  val photoPicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia(),
  ) { uri ->
    if (uri != null) {
      onOpenPhotoEditor("new", uri.toString(), pendingPhotoTool.tabName)
    }
  }

  val videoQuickPicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 8),
  ) { uris ->
    if (uris.isNotEmpty()) {
      val tool = pendingVideoTool.toolParam
      viewModel.createProjectWithMedia(uris) { createdId ->
        onOpenVideoProject(createdId, tool)
      }
    }
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color(0xFF0E0F14)),
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .windowInsetsPadding(WindowInsets.statusBars)
        .windowInsetsPadding(WindowInsets.navigationBars)
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 18.dp),
    ) {
      Spacer(modifier = Modifier.height(14.dp))

      // Top Header matching CutFrame Video & Photo Studio layout
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
      ) {
        Column {
          Text(
            text = "CutFrame",
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold,
            color = InkPrimary,
            letterSpacing = (-0.5).sp,
          )
          Spacer(modifier = Modifier.height(2.dp))
          Text(
            text = "Video & Photo Studio",
            fontSize = 13.sp,
            color = InkSecondary,
          )
        }

        Column(
          horizontalAlignment = Alignment.End,
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          IconButton(
            onClick = { showSettingsSheet = true },
            modifier = Modifier
              .size(34.dp)
              .testTag("home_settings_btn"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Settings,
              contentDescription = "Studio Settings",
              tint = InkSecondary,
              modifier = Modifier.size(22.dp),
            )
          }

          Box(
            modifier = Modifier
              .clip(RoundedCornerShape(14.dp))
              .background(Color(0xFF151924))
              .border(1.dp, CyanAccent.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
              .clickable { showAllProjectsSheet = true }
              .padding(horizontal = 12.dp, vertical = 5.dp),
          ) {
            Text(
              text = "${projects.size} ${if (projects.size == 1) "Project" else "Projects"}",
              style = TimecodeTextStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
              color = CyanAccent,
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(20.dp))

      // Dual Gradient Hero Action Cards (Video Project + Photo Editor)
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .widthIn(max = 720.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        HeroStudioCard(
          title = "New Video\nProject",
          subtitle = "Create multi-track\nvideo & audio editor",
          icon = Icons.Default.Videocam,
          gradient = Brush.linearGradient(
            listOf(
              Color(0xFFF91878),
              Color(0xFFA824D8),
              Color(0xFF6B21A8),
            )
          ),
          testTag = "new_video_project_btn",
          onClick = {
            viewModel.createProject { projectId ->
              onOpenVideoProject(projectId, "")
            }
          },
          modifier = Modifier.weight(1f),
        )

        HeroStudioCard(
          title = "Photo\nEditor",
          subtitle = "Retouch, filter, &\nedit single images",
          icon = Icons.Default.Photo,
          gradient = Brush.linearGradient(
            listOf(
              Color(0xFF3B82F6),
              Color(0xFF0EA5E9),
              Color(0xFF06B6D4),
            )
          ),
          testTag = "photo_editor_hero_btn",
          onClick = {
            pendingPhotoTool = PendingPhotoTool.STUDIO
            launchSafely {
              photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
          },
          modifier = Modifier.weight(1f),
        )
      }

      Spacer(modifier = Modifier.height(26.dp))

      // Quick Tools Section (3 top + 2 bottom cards matching layout)
      Text(
        text = "Quick Tools",
        fontSize = 18.sp,
        fontWeight = FontWeight.Bold,
        color = InkPrimary,
      )

      Spacer(modifier = Modifier.height(14.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        QuickToolTile(
          label = "AI Bg Removal",
          testTag = "quick_tool_ai_bg",
          onClick = {
            pendingPhotoTool = PendingPhotoTool.AI_BG
            launchSafely {
              photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
          },
          modifier = Modifier.weight(1f),
        ) {
          AiBgRemovalGraphic()
        }

        QuickToolTile(
          label = "Filters & Presets",
          testTag = "quick_tool_filters",
          onClick = { showFilterModeDialog = true },
          modifier = Modifier.weight(1f),
        ) {
          FiltersPresetsGraphic()
        }

        QuickToolTile(
          label = "Retouch",
          testTag = "quick_tool_retouch",
          onClick = {
            pendingPhotoTool = PendingPhotoTool.RETOUCH
            launchSafely {
              photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
          },
          modifier = Modifier.weight(1f),
        ) {
          Icon(
            imageVector = Icons.Default.FaceRetouchingNatural,
            contentDescription = "Retouch",
            tint = Color(0xFFFDA4AF),
            modifier = Modifier.size(32.dp),
          )
        }
      }

      Spacer(modifier = Modifier.height(10.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        QuickToolTile(
          label = "Speed Ramp",
          testTag = "quick_tool_speed_ramp",
          onClick = {
            pendingVideoTool = PendingVideoTool.SPEED
            launchSafely {
              videoQuickPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
            }
          },
          modifier = Modifier.weight(1f),
        ) {
          SpeedRampGraphic()
        }

        QuickToolTile(
          label = "Captions",
          testTag = "quick_tool_captions",
          onClick = {
            pendingVideoTool = PendingVideoTool.CAPTIONS
            launchSafely {
              videoQuickPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
            }
          },
          modifier = Modifier.weight(1f),
        ) {
          Icon(
            imageVector = Icons.Default.ClosedCaption,
            contentDescription = "Captions",
            tint = Color(0xFF67E8F9),
            modifier = Modifier.size(34.dp),
          )
        }

        Spacer(modifier = Modifier.weight(1f))
      }

      Spacer(modifier = Modifier.height(26.dp))

      // Recent Projects Header + See All Pill
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Recent Projects",
          fontSize = 18.sp,
          fontWeight = FontWeight.Bold,
          color = InkPrimary,
        )
        Surface(
          onClick = { showAllProjectsSheet = true },
          color = Color(0xFF1F222D),
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier.testTag("home_see_all_btn"),
        ) {
          Text(
            text = "See All",
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = InkSecondary,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
          )
        }
      }

      Spacer(modifier = Modifier.height(14.dp))

      if (projects.isEmpty()) {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF171922))
            .border(1.dp, StudioBorder, RoundedCornerShape(16.dp))
            .padding(vertical = 28.dp, horizontal = 20.dp),
          contentAlignment = Alignment.Center,
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
              imageVector = Icons.Default.MovieCreation,
              contentDescription = null,
              tint = InkMuted,
              modifier = Modifier.size(36.dp),
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
              text = "No recent projects yet",
              fontSize = 14.sp,
              fontWeight = FontWeight.SemiBold,
              color = InkPrimary,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = "Start a Video Project or open the Photo Editor above to begin.",
              fontSize = 12.sp,
              color = InkSecondary,
              textAlign = TextAlign.Center,
            )
          }
        }
      } else {
        LazyRow(
          contentPadding = PaddingValues(end = 8.dp),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          items(projects, key = { it.id }) { project ->
            RecentProjectCarouselCard(
              project = project,
              onOpen = {
                if (project.isPhotoProject) {
                  onOpenPhotoEditor(project.id, null, "retouch")
                } else {
                  onOpenVideoProject(project.id, "")
                }
              },
              onRename = { renameTarget = project },
              onDuplicate = { viewModel.duplicateProject(project.id) },
              onDelete = { viewModel.deleteProject(project.id) },
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(24.dp))
    }

    if (isPreparing) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(StudioObsidian.copy(alpha = 0.72f)),
        contentAlignment = Alignment.Center,
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          CircularProgressIndicator(color = CyanAccent)
          Spacer(modifier = Modifier.height(10.dp))
          Text("Preparing project...", color = InkPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
      }
    }
  }

  // Filters & Presets Mode Chooser Dialog
  if (showFilterModeDialog) {
    AlertDialog(
      onDismissRequest = { showFilterModeDialog = false },
      containerColor = StudioSurfaceElevated,
      title = { Text("Filters & Presets", fontWeight = FontWeight.Bold, color = InkPrimary) },
      text = {
        Text(
          text = "Apply color grades & presets to a photo or a video clip.",
          color = InkSecondary,
          fontSize = 13.sp,
        )
      },
      confirmButton = {
        Button(
          onClick = {
            showFilterModeDialog = false
            pendingPhotoTool = PendingPhotoTool.FILTERS
            launchSafely {
              photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = EffectSky),
        ) {
          Text("Edit Photo")
        }
      },
      dismissButton = {
        OutlinedButton(
          onClick = {
            showFilterModeDialog = false
            pendingVideoTool = PendingVideoTool.FILTERS
            launchSafely {
              videoQuickPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
            }
          },
        ) {
          Text("Edit Video", color = CyanAccent)
        }
      },
    )
  }

  // Rename Project Dialog
  renameTarget?.let { target ->
    var draftName by remember(target.id) { mutableStateOf(target.title) }
    AlertDialog(
      onDismissRequest = { renameTarget = null },
      containerColor = StudioSurfaceElevated,
      title = { Text("Rename Project", fontWeight = FontWeight.Bold, color = InkPrimary) },
      text = {
        OutlinedTextField(
          value = draftName,
          onValueChange = { draftName = it },
          singleLine = true,
          label = { Text("Project name") },
          modifier = Modifier.fillMaxWidth(),
        )
      },
      confirmButton = {
        Button(
          onClick = {
            if (draftName.isNotBlank()) {
              viewModel.renameProject(target.id, draftName)
            }
            renameTarget = null
          },
          colors = ButtonDefaults.buttonColors(containerColor = CoralAccent),
        ) {
          Text("Save")
        }
      },
      dismissButton = {
        TextButton(onClick = { renameTarget = null }) {
          Text("Cancel", color = InkSecondary)
        }
      },
    )
  }

  // Settings Modal Sheet
  if (showSettingsSheet) {
    ModalBottomSheet(
      onDismissRequest = { showSettingsSheet = false },
      containerColor = StudioSurface,
      contentColor = InkPrimary,
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 20.dp)
          .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text("Studio Settings", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = InkPrimary)

        Text("Default Aspect Ratio", fontSize = 12.sp, color = InkSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          AspectRatioOption.entries.forEach { ratio ->
            FilterChip(
              selected = settings.defaultRatio == ratio,
              onClick = { viewModel.updateSettings(settings.copy(defaultRatio = ratio)) },
              label = { Text(ratio.label, fontSize = 12.sp) },
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = CoralAccent,
                selectedLabelColor = InkPrimary,
              ),
            )
          }
        }

        Text("Default Export Resolution", fontSize = 12.sp, color = InkSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          ExportResolution.entries.forEach { res ->
            FilterChip(
              selected = settings.defaultResolution == res,
              onClick = { viewModel.updateSettings(settings.copy(defaultResolution = res)) },
              label = { Text(res.label, fontSize = 12.sp) },
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = CoralAccent,
                selectedLabelColor = InkPrimary,
              ),
            )
          }
        }

        Text("Default Frame Rate", fontSize = 12.sp, color = InkSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          listOf(24, 30, 60).forEach { fps ->
            FilterChip(
              selected = settings.defaultFps == fps,
              onClick = { viewModel.updateSettings(settings.copy(defaultFps = fps)) },
              label = { Text("$fps FPS", fontSize = 12.sp) },
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = CyanAccent,
                selectedLabelColor = StudioObsidian,
              ),
            )
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Snap to Frame Grid", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = InkPrimary)
            Text("Align timeline cuts to exact frame boundaries", fontSize = 11.sp, color = InkSecondary)
          }
          Switch(
            checked = settings.snapToFrameByDefault,
            onCheckedChange = { checked ->
              viewModel.updateSettings(settings.copy(snapToFrameByDefault = checked))
            },
            colors = SwitchDefaults.colors(checkedThumbColor = StudioObsidian, checkedTrackColor = CyanAccent),
          )
        }
      }
    }
  }

  // See All Projects Modal Sheet
  if (showAllProjectsSheet) {
    var searchQuery by remember { mutableStateOf("") }
    var filterKind by remember { mutableStateOf(ProjectFilterKind.ALL) }
    val filtered = remember(projects, searchQuery, filterKind) {
      projects.filter { p ->
        val matchesKind = when (filterKind) {
          ProjectFilterKind.ALL -> true
          ProjectFilterKind.VIDEOS -> !p.isPhotoProject
          ProjectFilterKind.PHOTOS -> p.isPhotoProject
        }
        val matchesQuery = searchQuery.isBlank() || p.title.contains(searchQuery, ignoreCase = true)
        matchesKind && matchesQuery
      }
    }

    ModalBottomSheet(
      onDismissRequest = { showAllProjectsSheet = false },
      containerColor = StudioSurface,
      contentColor = InkPrimary,
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .height(520.dp)
          .padding(horizontal = 18.dp),
      ) {
        Text("All Projects (${filtered.size})", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedTextField(
          value = searchQuery,
          onValueChange = { searchQuery = it },
          placeholder = { Text("Search projects...") },
          leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          listOf(
            ProjectFilterKind.ALL to "All",
            ProjectFilterKind.VIDEOS to "Videos",
            ProjectFilterKind.PHOTOS to "Photos",
          ).forEach { (kind, label) ->
            FilterChip(
              selected = filterKind == kind,
              onClick = { filterKind = kind },
              label = { Text(label) },
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = CyanAccent,
                selectedLabelColor = StudioObsidian,
              ),
            )
          }
        }
        Spacer(modifier = Modifier.height(10.dp))
        if (filtered.isEmpty()) {
          Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("No matching projects", color = InkSecondary, fontSize = 13.sp)
          }
        } else {
          LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 24.dp),
          ) {
            items(filtered, key = { it.id }) { proj ->
              RecentProjectCarouselCard(
                project = proj,
                cardWidthDp = null,
                onOpen = {
                  showAllProjectsSheet = false
                  if (proj.isPhotoProject) {
                    onOpenPhotoEditor(proj.id, null, "retouch")
                  } else {
                    onOpenVideoProject(proj.id, "")
                  }
                },
                onRename = { renameTarget = proj },
                onDuplicate = { viewModel.duplicateProject(proj.id) },
                onDelete = { viewModel.deleteProject(proj.id) },
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun HeroStudioCard(
  title: String,
  subtitle: String,
  icon: ImageVector,
  gradient: Brush,
  testTag: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .height(136.dp)
      .clip(RoundedCornerShape(20.dp))
      .background(gradient)
      .clickable(onClick = onClick)
      .padding(14.dp)
      .testTag(testTag),
    verticalArrangement = Arrangement.SpaceBetween,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Box(
        modifier = Modifier
          .size(44.dp)
          .clip(CircleShape)
          .background(Color.White.copy(alpha = 0.22f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = Color.White,
          modifier = Modifier.size(22.dp),
        )
      }
      Text(
        text = title,
        fontSize = 16.sp,
        lineHeight = 19.sp,
        fontWeight = FontWeight.Bold,
        color = Color.White,
      )
    }

    Text(
      text = subtitle,
      fontSize = 11.sp,
      lineHeight = 14.sp,
      color = Color.White.copy(alpha = 0.88f),
      maxLines = 2,
    )
  }
}

@Composable
private fun QuickToolTile(
  label: String,
  testTag: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  graphic: @Composable () -> Unit,
) {
  Column(
    modifier = modifier
      .height(92.dp)
      .clip(RoundedCornerShape(16.dp))
      .background(Color(0xFF1D202B))
      .border(1.dp, Color(0xFF282D3D), RoundedCornerShape(16.dp))
      .clickable(onClick = onClick)
      .padding(horizontal = 6.dp, vertical = 10.dp)
      .testTag(testTag),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Box(
      modifier = Modifier.size(38.dp),
      contentAlignment = Alignment.Center,
    ) {
      graphic()
    }
    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = label,
      fontSize = 11.sp,
      fontWeight = FontWeight.Medium,
      color = InkPrimary,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      textAlign = TextAlign.Center,
    )
  }
}

@Composable
private fun AiBgRemovalGraphic() {
  Box(contentAlignment = Alignment.Center) {
    Icon(
      imageVector = Icons.Default.AutoFixHigh,
      contentDescription = "AI Background Removal",
      tint = Color(0xFFE879F9),
      modifier = Modifier.size(30.dp),
    )
  }
}

@Composable
private fun FiltersPresetsGraphic() {
  Canvas(modifier = Modifier.size(34.dp)) {
    val r = size.minDimension * 0.25f
    val cx = size.width / 2f
    val cy = size.height / 2f
    drawCircle(
      color = Color(0xFFFACC15).copy(alpha = 0.85f),
      radius = r,
      center = Offset(cx, cy - r * 0.55f),
      blendMode = BlendMode.Screen,
    )
    drawCircle(
      color = Color(0xFFEC4899).copy(alpha = 0.85f),
      radius = r,
      center = Offset(cx - r * 0.55f, cy + r * 0.4f),
      blendMode = BlendMode.Screen,
    )
    drawCircle(
      color = Color(0xFF22D3EE).copy(alpha = 0.85f),
      radius = r,
      center = Offset(cx + r * 0.55f, cy + r * 0.4f),
      blendMode = BlendMode.Screen,
    )
  }
}

@Composable
private fun SpeedRampGraphic() {
  Canvas(modifier = Modifier.size(34.dp)) {
    val w = size.width
    val h = size.height
    drawLine(
      color = Color(0xFF475569),
      start = Offset(w * 0.14f, h * 0.82f),
      end = Offset(w * 0.86f, h * 0.82f),
      strokeWidth = 2.dp.toPx(),
      cap = StrokeCap.Round,
    )
    val curve = Path().apply {
      moveTo(w * 0.16f, h * 0.72f)
      cubicTo(w * 0.42f, h * 0.72f, w * 0.48f, h * 0.22f, w * 0.82f, h * 0.22f)
    }
    drawPath(
      path = curve,
      color = SubtitleEmerald,
      style = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round),
    )
    val arrowY = h * 0.56f
    drawPath(
      path = Path().apply {
        moveTo(w * 0.48f, arrowY - 4.dp.toPx())
        lineTo(w * 0.62f, arrowY)
        lineTo(w * 0.48f, arrowY + 4.dp.toPx())
        close()
      },
      color = SubtitleEmerald,
    )
    drawPath(
      path = Path().apply {
        moveTo(w * 0.64f, arrowY - 4.dp.toPx())
        lineTo(w * 0.78f, arrowY)
        lineTo(w * 0.64f, arrowY + 4.dp.toPx())
        close()
      },
      color = SubtitleEmerald,
    )
  }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun RecentProjectCarouselCard(
  project: TimelineProject,
  cardWidthDp: Int? = 148,
  onOpen: () -> Unit,
  onRename: () -> Unit,
  onDuplicate: () -> Unit,
  onDelete: () -> Unit,
) {
  var menuExpanded by remember { mutableStateOf(false) }
  val editedLabel = remember(project.updatedAtMs) {
    formatEditedRelative(project.updatedAtMs)
  }

  Column(
    modifier = (if (cardWidthDp != null) Modifier.width(cardWidthDp.dp) else Modifier.fillMaxWidth())
      .combinedClickable(
        onClick = onOpen,
        onLongClick = { menuExpanded = true },
      )
      .testTag("project_card_${project.id}"),
  ) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .aspectRatio(1.08f)
        .clip(RoundedCornerShape(14.dp))
        .background(StudioSurfaceElevated)
        .border(1.dp, Color(0xFF272B3A), RoundedCornerShape(14.dp)),
    ) {
      if (!project.coverUri.isNullOrBlank()) {
        AsyncImage(
          model = Uri.parse(project.coverUri),
          contentDescription = project.title,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize(),
        )
      } else {
        Icon(
          imageVector = if (project.isPhotoProject) Icons.Outlined.Image else Icons.Default.PlayArrow,
          contentDescription = null,
          tint = InkMuted,
          modifier = Modifier
            .size(34.dp)
            .align(Alignment.Center),
        )
      }

      // Context menu button (top-right subtle pill)
      Box(
        modifier = Modifier
          .align(Alignment.TopEnd)
          .padding(4.dp),
      ) {
        IconButton(
          onClick = { menuExpanded = true },
          modifier = Modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(StudioObsidian.copy(alpha = 0.55f)),
        ) {
          Icon(
            imageVector = Icons.Default.MoreVert,
            contentDescription = "Project menu",
            tint = InkPrimary,
            modifier = Modifier.size(16.dp),
          )
        }
        DropdownMenu(
          expanded = menuExpanded,
          onDismissRequest = { menuExpanded = false },
          containerColor = StudioSurfaceElevated,
        ) {
          DropdownMenuItem(
            text = { Text("Rename", color = InkPrimary) },
            leadingIcon = { Icon(Icons.Default.DriveFileRenameOutline, contentDescription = null, tint = InkPrimary) },
            onClick = {
              menuExpanded = false
              onRename()
            },
          )
          DropdownMenuItem(
            text = { Text("Duplicate", color = InkPrimary) },
            leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null, tint = InkPrimary) },
            onClick = {
              menuExpanded = false
              onDuplicate()
            },
          )
          DropdownMenuItem(
            text = { Text("Delete", color = CoralAccent) },
            leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = CoralAccent) },
            onClick = {
              menuExpanded = false
              onDelete()
            },
          )
        }
      }

      // Bottom-Right Duration or PHOTO Badge (exact style of reference)
      Surface(
        color = Color(0xBD090A0F),
        shape = RoundedCornerShape(6.dp),
        modifier = Modifier
          .align(Alignment.BottomEnd)
          .padding(7.dp),
      ) {
        if (project.isPhotoProject) {
          Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.Image,
              contentDescription = null,
              tint = InkPrimary,
              modifier = Modifier.size(12.dp),
            )
            Text(
              text = "PHOTO",
              fontSize = 10.sp,
              fontWeight = FontWeight.SemiBold,
              color = InkPrimary,
            )
          }
        } else {
          Text(
            text = formatTimecode(project.totalDurationMs),
            style = TimecodeTextStyle.copy(fontSize = 11.sp),
            color = InkPrimary,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
          )
        }
      }
    }

    Spacer(modifier = Modifier.height(7.dp))
    Text(
      text = project.title,
      fontSize = 13.sp,
      fontWeight = FontWeight.SemiBold,
      color = InkPrimary,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    Spacer(modifier = Modifier.height(1.dp))
    Text(
      text = editedLabel,
      fontSize = 11.sp,
      color = InkSecondary,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

private fun formatEditedRelative(updatedAtMs: Long): String {
  val diffMs = (System.currentTimeMillis() - updatedAtMs).coerceAtLeast(0L)
  val mins = diffMs / 60_000L
  val hours = diffMs / 3_600_000L
  val days = diffMs / 86_400_000L
  return when {
    mins < 1L -> "Edited just now"
    mins < 60L -> "Edited $mins min ago"
    hours < 24L -> "Edited $hours ${if (hours == 1L) "hour" else "hours"} ago"
    days == 1L -> "Edited yesterday"
    days < 7L -> "Edited $days days ago"
    else -> "Edited ${SimpleDateFormat("MMM d", Locale.US).format(Date(updatedAtMs))}"
  }
}
