package com.nexio.pixiv.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.data.FeedbackKind
import com.nexio.pixiv.data.I18n.t

/**
 * 一条反馈走过的阶段。
 *
 * 服务端的 9 个状态压到这 5 段上：`reviewing` 并入首段（都还没排期），
 * `done` 并入「待发版」（代码做完但用户还拿不到，对用户是同一件事）。
 * `rejected` / `duplicate` 不画进度 —— 那是终止态。
 */
internal enum class FeedbackStage(val index: Int) {
    Received(0),
    Planned(1),
    InProgress(2),
    PendingRelease(3),
    Released(4),
    Closed(-1),
    ;

    fun label(kind: FeedbackKind): String = when (this) {
        Received -> t("已收到")
        Planned -> t("已排期")
        InProgress -> if (kind == FeedbackKind.Bug) t("修复中") else t("开发中")
        PendingRelease -> t("待发版")
        Released -> t("已发布")
        Closed -> t("已关闭")
    }

    companion object {
        val steps: List<FeedbackStage> = listOf(Received, Planned, InProgress, PendingRelease, Released)

        fun of(status: String): FeedbackStage = when (status) {
            "pending", "received", "reviewing" -> Received
            "planned" -> Planned
            "in_progress" -> InProgress
            "done", "pending_release" -> PendingRelease
            "released" -> Released
            "rejected", "duplicate" -> Closed
            else -> Received
        }
    }
}

/** 状态 → 展示文案；`in_progress` 在 Bug 和新功能上措辞不同。 */
internal fun feedbackStatusLabel(status: String, kind: FeedbackKind): String = when (status) {
    "pending" -> t("待处理")
    "received" -> t("已收到")
    "reviewing" -> t("评估中")
    "planned" -> t("已排期")
    "in_progress" -> if (kind == FeedbackKind.Bug) t("修复中") else t("开发中")
    "done" -> t("开发完成")
    "pending_release" -> t("开发完成待发版")
    "released" -> t("已发版")
    "rejected" -> t("暂不采纳")
    "duplicate" -> t("重复提交")
    else -> status
}

/** 阶段主色：灰（已收到）→ 蓝（已排期）→ 橙（开发中）→ 紫（待发版）→ 绿（已发布）。只用于进度条。 */
@Composable
private fun stageColor(stage: FeedbackStage): Color {
    val dark = NexioTheme.isDark
    return when (stage) {
        FeedbackStage.Received -> if (dark) Color(0xFF9A9AA0) else Color(0xFF8C8C92)
        FeedbackStage.Planned -> if (dark) Color(0xFF7EB0FF) else Color(0xFF3D7DE0)
        FeedbackStage.InProgress -> if (dark) Color(0xFFFFB454) else Color(0xFFE08919)
        FeedbackStage.PendingRelease -> if (dark) Color(0xFFB3A1FF) else Color(0xFF7559E8)
        FeedbackStage.Released -> if (dark) Color(0xFF5ACB78) else Color(0xFF2E9C52)
        FeedbackStage.Closed -> if (dark) Color(0xFF7A7A80) else Color(0xFF8C8C92)
    }
}

/**
 * 阶段进度条：五段胶囊拼成一条轨，走到的段填当前阶段色，没走到的留淡轨，右侧跟同色的阶段文字。
 */
@Composable
internal fun FeedbackStageBar(
    status: String,
    kind: FeedbackKind,
    modifier: Modifier = Modifier,
) {
    val theme = NexioTheme.colorScheme
    val stage = FeedbackStage.of(status)
    val label = if (status == "pending") t("待处理") else stage.label(kind)

    if (stage == FeedbackStage.Closed) {
        NexioText(
            text = "${t("已结束")} · ${feedbackStatusLabel(status, kind)}",
            style = NexioTheme.textStyles.body2,
            color = theme.onSurfaceVariant,
            modifier = modifier.fillMaxWidth(),
        )
        return
    }

    val activeColor by animateColorAsState(stageColor(stage), tween(260), label = "feedbackStageColor")
    val trackColor = theme.onSurface.copy(alpha = 0.08f)
    val filled = stage.index + 1

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            repeat(FeedbackStage.steps.size) { i ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(if (i < filled) activeColor else trackColor),
                )
            }
        }
        NexioText(
            text = label,
            style = NexioTheme.textStyles.body2,
            color = activeColor,
            modifier = Modifier.padding(start = 10.dp),
            maxLines = 1,
        )
    }
}

/** 类型标签：一行小字（「Bug 反馈」/「功能建议」）。 */
@Composable
internal fun FeedbackKindLabel(
    kind: FeedbackKind,
    modifier: Modifier = Modifier,
) {
    NexioText(
        text = if (kind == FeedbackKind.Bug) t("Bug 反馈") else t("功能建议"),
        modifier = modifier,
        style = NexioTheme.textStyles.body2,
        color = NexioTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
    )
}

/** 官方回复：带「官方回复」标注的浅色块，与普通说明区分开；空内容不占位。 */
@Composable
internal fun FeedbackReplyBlock(
    reply: String,
    modifier: Modifier = Modifier,
) {
    if (reply.isBlank()) return
    val theme = NexioTheme.colorScheme
    Column(
        modifier = modifier
            .fillMaxWidth()
            .continuousClip(10.dp)
            .background(theme.primary.copy(alpha = 0.08f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        NexioText(
            text = t("官方回复"),
            style = NexioTheme.textStyles.footnote1,
            fontWeight = FontWeight.Medium,
            color = theme.primary,
        )
        Spacer(modifier = Modifier.height(4.dp))
        NexioText(
            text = reply,
            style = NexioTheme.textStyles.body2,
            color = theme.onSurfaceVariant,
        )
    }
}
