package com.maslul.app.live

import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.maslul.app.MainActivity
import com.maslul.app.R
import com.maslul.app.data.Shortcuts

/** Keeps the launcher's shortcuts (see [Shortcuts]) in step with the places and trips saved. */
object LauncherShortcuts {
    /** The shortcut a launch came from: the ways there now (see [MainActivity]). */
    const val EXTRA_SHORTCUT = "shortcut"

    fun publish(ctx: Context, shortcuts: List<Shortcuts.Shortcut>) {
        val list = shortcuts.mapIndexed { rank, s ->
            ShortcutInfoCompat.Builder(ctx, s.id)
                .setShortLabel(s.label)
                .setLongLabel(s.longLabel)
                .setRank(rank)
                .setIcon(IconCompat.createWithResource(ctx, icon(s.kind)))
                .setIntent(Intent(ctx, MainActivity::class.java).setAction(Intent.ACTION_VIEW).putExtra(EXTRA_SHORTCUT, s.id))
                .build()
        }
        runCatching { ShortcutManagerCompat.setDynamicShortcuts(ctx, list) }
    }

    /** That shortcut [id] was used: launchers rank the ones used most first. */
    fun used(ctx: Context, id: String) {
        runCatching { ShortcutManagerCompat.reportShortcutUsed(ctx, id) }
    }

    private fun icon(kind: Shortcuts.Kind) = when (kind) {
        Shortcuts.Kind.HOME -> R.drawable.shortcut_home
        Shortcuts.Kind.WORK -> R.drawable.shortcut_work
        Shortcuts.Kind.TRIP -> R.drawable.shortcut_trip
        Shortcuts.Kind.PLACE -> R.drawable.shortcut_place
    }
}
