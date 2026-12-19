package com.offlineshare.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Note
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.MovieFilter
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Notes
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderDelete
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Preview
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.CellWifi
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.material3.Surface
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.offlineshare.R
import com.offlineshare.ui.compose.NaghlColors
import com.offlineshare.ui.compose.NaghlTheme
import com.offlineshare.ui.compose.isRtlFromTag
import com.offlineshare.utils.Prefs

class ToolsActivity : BaseActivity() {
    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val rtl = isRtlFromTag(Prefs.getLanguage(this))
        setContent {
            NaghlTheme(rtl = rtl) {
                Scaffold(
                    containerColor = NaghlColors.Background,
                    topBar = {
                        TopAppBar(
                            title = {
                                Text(stringResource(R.string.tools), fontWeight = FontWeight.Bold)
                            },
                            navigationIcon = {
                                IconButton(onClick = { finish() }) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = NaghlColors.Primary,
                                titleContentColor = Color.White,
                                navigationIconContentColor = Color.White
                            )
                        )
                    }
                ) { padding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding)
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp)
                    ) {
                        ToolSection(stringResource(R.string.tools_transfer))
                        ToolRow(stringResource(R.string.send_files), Icons.AutoMirrored.Filled.Send, Color(0xFF1565C0)) {
                            startActivity(Intent(this@ToolsActivity, SendActivity::class.java))
                        }
                        ToolRow(stringResource(R.string.receive_files), Icons.Default.Download, Color(0xFF00897B)) {
                            startActivity(Intent(this@ToolsActivity, ReceiveActivity::class.java))
                        }
                        ToolRow(stringResource(R.string.guide_title), Icons.Default.MenuBook, Color(0xFF0288D1)) {
                            startActivity(Intent(this@ToolsActivity, ConnectionGuideActivity::class.java))
                        }

                        Spacer(Modifier.height(12.dp))
                        ToolSection(stringResource(R.string.tools_clean))
                        ToolRow(stringResource(R.string.tool_meta_batch), Icons.Default.CleaningServices, Color(0xFFEF6C00)) {
                            startActivity(Intent(this@ToolsActivity, MetadataCleanerActivity::class.java))
                        }
                        ToolRow(stringResource(R.string.tool_pdf), Icons.Default.PictureAsPdf, Color(0xFFC62828)) {
                            startActivity(Intent(this@ToolsActivity, PdfMakerActivity::class.java))
                        }

                        Spacer(Modifier.height(12.dp))
                        ToolSection(stringResource(R.string.tools_security))
                        ToolRow(stringResource(R.string.tool_lock), Icons.Default.Lock, Color(0xFF5E35B1)) {
                            startActivity(Intent(this@ToolsActivity, FileLockActivity::class.java))
                        }
                        ToolRow(stringResource(R.string.tool_notes), Icons.Default.Note, Color(0xFF00838F)) {
                            startActivity(Intent(this@ToolsActivity, SecureNotesActivity::class.java))
                        }

                        Spacer(Modifier.height(12.dp))
                        ToolSection(stringResource(R.string.tools_qr))
                        ToolRow(stringResource(R.string.tool_qr), Icons.Default.QrCode2, Color(0xFF3949AB)) {
                            startActivity(Intent(this@ToolsActivity, QrToolsActivity::class.java))
                        }

                        
                        
                        ToolRow(stringResource(R.string.tool_translate), Icons.Default.Translate, Color(0xFF00897B)) {
                            startActivity(Intent(this@ToolsActivity, TranslateActivity::class.java))
                        }

                        
                        ToolRow(stringResource(R.string.tool_logs), Icons.Default.BugReport, Color(0xFF455A64)) {
                            startActivity(Intent(this@ToolsActivity, LogViewerActivity::class.java))
                        }

                        ToolRow(stringResource(R.string.tool_radar), Icons.Default.Radar, Color(0xFF00897B)) {
                            startActivity(Intent(this@ToolsActivity, NearbyRadarActivity::class.java))
                        }
                        ToolRow(stringResource(R.string.tool_pdf_word), Icons.Default.Description, Color(0xFF1565C0)) {
                            startActivity(Intent(this@ToolsActivity, PdfToWordActivity::class.java))
                        }

                        ToolRow(stringResource(R.string.tool_speed), Icons.Default.Speed, Color(0xFF0277BD)) {
                            startActivity(Intent(this@ToolsActivity, LanSpeedActivity::class.java))
                        }


                        Spacer(Modifier.height(12.dp))
                        ToolSection(stringResource(R.string.tools_life))
                        ToolRow(stringResource(R.string.tool_planner), Icons.Default.Event, Color(0xFF00897B)) {
                            startActivity(Intent(this@ToolsActivity, PlannerActivity::class.java))
                        }
                        ToolRow(stringResource(R.string.tool_notes_list), Icons.Default.Notes, Color(0xFF5D4037)) {
                            startActivity(Intent(this@ToolsActivity, NotesListActivity::class.java))
                        }
                        ToolRow(stringResource(R.string.tool_weather), Icons.Default.WbSunny, Color(0xFF0288D1)) {
                            startActivity(Intent(this@ToolsActivity, WeatherActivity::class.java))
                        }

                        Spacer(Modifier.height(12.dp))
                        ToolSection(stringResource(R.string.tools_media))
                        
                        ToolRow(stringResource(R.string.tool_file_manager), Icons.Default.Folder, Color(0xFF1565C0)) {
                            startActivity(Intent(this@ToolsActivity, FileManagerActivity::class.java))
                        }
                        ToolRow(stringResource(R.string.tool_duplicates), Icons.Default.ContentCopy, Color(0xFF6A1B9A)) {
                            startActivity(Intent(this@ToolsActivity, DuplicatePhotosActivity::class.java))
                        }
                        ToolRow(stringResource(R.string.tool_compress), Icons.Default.MovieFilter, Color(0xFFC62828)) {
                            startActivity(Intent(this@ToolsActivity, VideoCompressActivity::class.java))
                        }

                        ToolRow(stringResource(R.string.tool_storage), Icons.Default.FolderDelete, Color(0xFF455A64)) {
                            startActivity(Intent(this@ToolsActivity, StorageCleanerActivity::class.java))
                        }
                        ToolRow(stringResource(R.string.tool_safebox), Icons.Default.Security, Color(0xFF5E35B1)) {
                            startActivity(Intent(this@ToolsActivity, SafeBoxActivity::class.java))
                        }
                        ToolRow(stringResource(R.string.tool_music), Icons.Default.LibraryMusic, Color(0xFF00897B)) {
                            startActivity(Intent(this@ToolsActivity, MusicPlayerActivity::class.java))
                        }
                        ToolRow(stringResource(R.string.tool_video), Icons.Default.VideoLibrary, Color(0xFFC62828)) {
                            startActivity(Intent(this@ToolsActivity, VideoPlayerActivity::class.java))
                        }
                        ToolRow(stringResource(R.string.tool_preview), Icons.Default.Preview, Color(0xFF37474F)) {
                            startActivity(Intent(this@ToolsActivity, FilePreviewActivity::class.java))
                        }
                        ToolRow(stringResource(R.string.tool_downloader), Icons.Default.CloudDownload, Color(0xFFE65100)) {
                            startActivity(Intent(this@ToolsActivity, MediaDownloadActivity::class.java))
                        }

                        ToolRow(stringResource(R.string.tool_remote_pc), Icons.Default.Computer, Color(0xFF263238)) {
                            startActivity(Intent(this@ToolsActivity, RemotePcActivity::class.java))
                        }

                        ToolSection(stringResource(R.string.tool_udp_send).substringBefore(" "))
                        ToolRow(stringResource(R.string.tool_udp_send), Icons.Default.SwapVert, Color(0xFF00695C)) {
                            startActivity(Intent(this@ToolsActivity, UdpSendActivity::class.java))
                        }
                        ToolRow(stringResource(R.string.tool_udp_recv), Icons.Default.CellWifi, Color(0xFF00897B)) {
                            startActivity(Intent(this@ToolsActivity, UdpReceiveActivity::class.java))
                        }



                        Spacer(Modifier.height(24.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolSection(title: String) {
    Text(
        text = title,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(bottom = 10.dp, top = 8.dp)
    )
}

@Composable
private fun ToolRow(title: String, icon: ImageVector, accent: Color, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.98f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "toolScale"
    )
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = Color.White,
        shadowElevation = if (pressed) 1.dp else 4.dp,
        tonalElevation = 0.dp
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(accent.copy(alpha = 0.12f), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(14.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = NaghlColors.Ink,
                modifier = Modifier.weight(1f)
            )
            Icon(
                Icons.Default.ChevronRight,
                contentDescription = null,
                tint = NaghlColors.Muted.copy(alpha = 0.6f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

