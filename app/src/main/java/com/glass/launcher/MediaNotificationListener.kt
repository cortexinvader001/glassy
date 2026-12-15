package com.glass.launcher

import android.service.notification.NotificationListenerService

/**
 * Intentionally empty. Android only lets an app call
 * MediaSessionManager.getActiveSessions() if it owns an enabled NotificationListenerService.
 * The user enables it once in Settings > Notification access.
 */
class MediaNotificationListener : NotificationListenerService()
