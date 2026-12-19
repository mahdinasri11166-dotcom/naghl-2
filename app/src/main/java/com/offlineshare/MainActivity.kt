package com.offlineshare

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.offlineshare.ui.AboutActivity
import com.offlineshare.ui.BaseActivity
import com.offlineshare.ui.ConnectionGuideActivity
import com.offlineshare.ui.HistoryActivity
import com.offlineshare.ui.MetadataCleanerActivity
import com.offlineshare.ui.MusicPlayerActivity
import com.offlineshare.ui.OnboardingActivity
import com.offlineshare.ui.PrivacyActivity
import com.offlineshare.ui.ReceiveActivity
import com.offlineshare.ui.SafeBoxActivity
import com.offlineshare.ui.SendActivity
import com.offlineshare.ui.SettingsActivity
import com.offlineshare.ui.StorageCleanerActivity
import com.offlineshare.ui.ToolsActivity
import com.offlineshare.ui.compose.NaghlColors
import com.offlineshare.ui.compose.NaghlTheme
import com.offlineshare.ui.compose.isRtlFromTag
import com.offlineshare.utils.AvatarHelper
import com.offlineshare.utils.AppLog
import com.offlineshare.utils.Prefs

class MainActivity : BaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!Prefs.isOnboardingDone(this)) {
            startActivity(Intent(this, OnboardingActivity::class.java))
            finish()
            return
        }
        val rtl = isRtlFromTag(Prefs.getLanguage(this))
        setContent {
            NaghlTheme(rtl = rtl) {
                HomeScreen(
                    deviceName = Prefs.getDeviceName(this),
                    version = BuildConfig.VERSION_NAME,
                    avatar = remember { AvatarHelper.loadAvatar(this, 128) },
                    onSend = { startActivity(Intent(this, SendActivity::class.java)) },
                    onReceive = { startActivity(Intent(this, ReceiveActivity::class.java)) },
                    onMeta = { startActivity(Intent(this, MetadataCleanerActivity::class.java)) },
                    onSettings = { startActivity(Intent(this, SettingsActivity::class.java)) },
                    onTools = { startActivity(Intent(this, ToolsActivity::class.java)) },
                    onGuide = { startActivity(Intent(this, ConnectionGuideActivity::class.java)) },
                    onHistory = { startActivity(Intent(this, HistoryActivity::class.java)) },
                    onPrivacy = { startActivity(Intent(this, PrivacyActivity::class.java)) },
                    onAbout = { startActivity(Intent(this, AboutActivity::class.java)) },
                    onSafeBox = { startActivity(Intent(this, SafeBoxActivity::class.java)) },
                    onStorage = { startActivity(Intent(this, StorageCleanerActivity::class.java)) },
                    onMusic = { startActivity(Intent(this, MusicPlayerActivity::class.java)) }
                )
            }
        }
        AppLog.i(AppLog.Cat.UI, "MainActivity open")
        handleShareIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShareIntent(intent)
    }

    private fun handleShareIntent(intent: Intent?) {
        if (intent == null) return
        val action = intent.action ?: return
        if (action != Intent.ACTION_SEND && action != Intent.ACTION_SEND_MULTIPLE) return
        startActivity(
            Intent(this, SendActivity::class.java).apply {
                this.action = intent.action
                putExtras(intent)
                intent.type?.let { type = it }
            }
        )
    }
}

@Composable
private fun HomeScreen(
    deviceName: String,
    version: String,
    avatar: android.graphics.Bitmap,
    onSend: () -> Unit,
    onReceive: () -> Unit,
    onMeta: () -> Unit,
    onSettings: () -> Unit,
    onTools: () -> Unit,
    onGuide: () -> Unit,
    onHistory: () -> Unit,
    onPrivacy: () -> Unit,
    onAbout: () -> Unit,
    onSafeBox: () -> Unit,
    onStorage: () -> Unit,
    onMusic: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(NaghlColors.HeroBrush)
                .padding(bottom = 28.dp)
        ) {
            Box(
                Modifier
                    .size(140.dp)
                    .offset(x = (-30).dp, y = (-20).dp)
                    .background(Color.White.copy(alpha = 0.08f), CircleShape)
                    .align(Alignment.TopStart)
            )
            Box(
                Modifier
                    .size(100.dp)
                    .offset(x = 40.dp, y = 10.dp)
                    .background(Color.White.copy(alpha = 0.06f), CircleShape)
                    .align(Alignment.TopEnd)
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 28.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        bitmap = avatar.asImageBitmap(),
                        contentDescription = null,
                        modifier = Modifier
                            .size(52.dp)
                            .shadow(8.dp, CircleShape)
                            .clip(CircleShape)
                            .border(2.dp, Color.White.copy(alpha = 0.7f), CircleShape)
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.app_name),
                            color = Color.White,
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = deviceName,
                            color = Color.White.copy(alpha = 0.9f),
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color.White.copy(alpha = 0.18f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Wifi,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.badge_offline),
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.hotspot_hint),
                    color = Color.White.copy(alpha = 0.95f),
                    fontSize = 13.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        Column(
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .offset(y = (-14).dp)
        ) {
            SectionLabel(stringResource(R.string.tools_transfer))
            FeatureCard(
                title = stringResource(R.string.send_files),
                subtitle = stringResource(R.string.send_subtitle),
                icon = Icons.AutoMirrored.Filled.Send,
                gradient = NaghlColors.CardSend,
                accent = Color(0xFF1565C0),
                onClick = onSend
            )
            FeatureCard(
                title = stringResource(R.string.receive_files),
                subtitle = stringResource(R.string.receive_subtitle),
                icon = Icons.Default.Download,
                gradient = NaghlColors.CardReceive,
                accent = Color(0xFF00897B),
                onClick = onReceive
            )
            FeatureCard(
                title = stringResource(R.string.clean_metadata),
                subtitle = stringResource(R.string.metadata_subtitle),
                icon = Icons.Default.CleaningServices,
                gradient = NaghlColors.CardMeta,
                accent = Color(0xFFEF6C00),
                onClick = onMeta
            )
            FeatureCard(
                title = stringResource(R.string.settings),
                subtitle = stringResource(R.string.settings_subtitle),
                icon = Icons.Default.Settings,
                gradient = NaghlColors.CardSettings,
                accent = Color(0xFF7B1FA2),
                onClick = onSettings
            )

            Spacer(Modifier.height(14.dp))
            SectionLabel(stringResource(R.string.tools))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                PillAction(
                    modifier = Modifier.weight(1f),
                    title = stringResource(R.string.guide_title),
                    icon = Icons.Default.MenuBook,
                    brush = Brush.horizontalGradient(listOf(Color(0xFF1E88E5), Color(0xFF26C6DA))),
                    onClick = onGuide
                )
                PillAction(
                    modifier = Modifier.weight(1f),
                    title = stringResource(R.string.tools),
                    icon = Icons.Default.Build,
                    brush = Brush.horizontalGradient(listOf(Color(0xFF7C4DFF), Color(0xFF448AFF))),
                    onClick = onTools
                )
            }

            Spacer(Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                MiniChip(Modifier.weight(1f), stringResource(R.string.history), Icons.Default.History, onHistory)
                MiniChip(Modifier.weight(1f), stringResource(R.string.privacy), Icons.Default.PrivacyTip, onPrivacy)
                MiniChip(Modifier.weight(1f), stringResource(R.string.about), Icons.Default.Info, onAbout)
            }
            Spacer(Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                MiniChip(Modifier.weight(1f), stringResource(R.string.tool_safebox), Icons.Default.Lock, onSafeBox)
                MiniChip(Modifier.weight(1f), stringResource(R.string.tool_storage), Icons.Default.CleaningServices, onStorage)
                MiniChip(Modifier.weight(1f), stringResource(R.string.tool_music), Icons.Default.LibraryMusic, onMusic)
            }

            Text(
                text = "v$version · ${stringResource(R.string.team_credit)}",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 20.dp),
                textAlign = TextAlign.Center,
                color = NaghlColors.Muted,
                fontSize = 12.sp
            )
        }
    }
}

@Composable
private fun FeatureCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    gradient: List<Color>,
    accent: Color,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "cardScale"
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .scale(scale)
            .shadow(
                10.dp,
                RoundedCornerShape(22.dp),
                ambientColor = accent.copy(alpha = 0.25f),
                spotColor = accent.copy(alpha = 0.35f)
            )
            .clip(RoundedCornerShape(22.dp))
            .background(Brush.linearGradient(gradient))
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .shadow(6.dp, CircleShape)
                    .clip(CircleShape)
                    .background(accent),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(26.dp))
            }
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = NaghlColors.Ink)
                Text(
                    subtitle,
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp,
                    color = NaghlColors.Muted,
                    modifier = Modifier.padding(top = 4.dp),
                    maxLines = 2
                )
            }
            Icon(
                Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = accent.copy(alpha = 0.7f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun PillAction(
    modifier: Modifier = Modifier,
    title: String,
    icon: ImageVector,
    brush: Brush,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(54.dp)
            .shadow(8.dp, RoundedCornerShape(16.dp))
            .clip(RoundedCornerShape(16.dp))
            .background(brush)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                title,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        color = NaghlColors.Muted,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 4.dp, start = 4.dp)
    )
}

@Composable
private fun MiniChip(
    modifier: Modifier = Modifier,
    title: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .height(48.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 5.dp,
        tonalElevation = 1.dp
    ) {
        Row(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(4.dp))
            Text(
                title,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
