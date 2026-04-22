package com.april.internproject.service;


import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * NotificationService - Smart Notification Batching
 *
 * Implements the notification throttling strategy:
 * 1. First notification → Send immediately + Set cooldown
 * 2. Subsequent notifications → Queue in Redis list
 * 3. CRON job every 5 minutes → Sweep and send batched notifications
 *
 * This prevents notification spam while keeping users engaged
 */
@Service
@Slf4j
@EnableScheduling
@RequiredArgsConstructor
public class Notificationservice {
    private final RedisTemplate<String, Object> redisTemplate;

    // Redis key patterns
    private static final String COOLDOWN_KEY = "user:%d:notif_cooldown";
    private static final String PENDING_NOTIFS_KEY = "user:%d:pending_notifs";
    private static final String ALL_USERS_WITH_PENDING = "users_with_pending_notifs";

    // Cooldown duration
    private static final int COOLDOWN_MINUTES = 15;

    /**
     * Process a bot interaction notification
     * Either sends immediately or queues for later
     */
    public void notifyUserOfBotInteraction(Long userId, String botName, String interactionType) {
        log.debug("Processing notification for user {} from bot {}", userId, botName);

        String cooldownKey = String.format(COOLDOWN_KEY, userId);

        // Check if user has active cooldown
        Boolean hasCooldown = redisTemplate.hasKey(cooldownKey);

        if (hasCooldown != null && hasCooldown) {
            // User is in cooldown → Queue the notification
            queueNotification(userId, botName, interactionType);
        } else {
            // No cooldown → Send immediately and set cooldown
            sendImmediateNotification(userId, botName, interactionType);
            setNotificationCooldown(userId);
        }
    }

    /**
     * Send immediate notification and log to console
     */
    private void sendImmediateNotification(Long userId, String botName, String interactionType) {
        String message = String.format("Push Notification Sent to User %d: Bot %s %s",
                userId, botName, interactionType);

        // In production, this would call FCM/APNS
        log.info("📱 {}", message);
        System.out.println(message);
    }

    /**
     * Queue notification for later batch processing
     */
    private void queueNotification(Long userId, String botName, String interactionType) {
        String pendingKey = String.format(PENDING_NOTIFS_KEY, userId);
        String notification = String.format("Bot %s %s", botName, interactionType);

        // Add to pending notifications list
        redisTemplate.opsForList().rightPush(pendingKey, notification);

        // Track this user has pending notifications
        redisTemplate.opsForSet().add(ALL_USERS_WITH_PENDING, userId.toString());

        log.debug("Queued notification for user {}: {}", userId, notification);
    }

    /**
     * Set cooldown to prevent immediate notifications for next 15 minutes
     */
    private void setNotificationCooldown(Long userId) {
        String cooldownKey = String.format(COOLDOWN_KEY, userId);
        redisTemplate.opsForValue().set(cooldownKey, "1", COOLDOWN_MINUTES, TimeUnit.MINUTES);
        log.debug("Set {}-minute cooldown for user {}", COOLDOWN_MINUTES, userId);
    }

    /**
     * CRON SWEEPER - Runs every 5 minutes (for testing)
     * In production, this would run every 15 minutes
     *
     * Scans for users with pending notifications and sends batched summaries
     */
    @Scheduled(fixedRate = 5 * 60 * 1000) // Every 5 minutes
    public void sweepPendingNotifications() {
        log.info("🧹 Starting notification sweep...");

        // Get all users with pending notifications
        Set<Object> userIds = redisTemplate.opsForSet().members(ALL_USERS_WITH_PENDING);

        if (userIds == null || userIds.isEmpty()) {
            log.info("No pending notifications to process");
            return;
        }

        int processedUsers = 0;
        int totalNotifications = 0;

        for (Object userIdObj : userIds) {
            try {
                Long userId = Long.parseLong(userIdObj.toString());
                int count = processPendingNotificationsForUser(userId);

                if (count > 0) {
                    processedUsers++;
                    totalNotifications += count;
                }
            } catch (Exception e) {
                log.error("Error processing notifications for user {}: {}", userIdObj, e.getMessage());
            }
        }

        log.info("✅ Sweep complete: {} users processed, {} notifications sent",
                processedUsers, totalNotifications);
    }

    /**
     * Process all pending notifications for a single user
     * Returns the count of notifications processed
     */
    private int processPendingNotificationsForUser(Long userId) {
        String pendingKey = String.format(PENDING_NOTIFS_KEY, userId);

        // Get all pending notifications
        List<Object> notifications = redisTemplate.opsForList().range(pendingKey, 0, -1);

        if (notifications == null || notifications.isEmpty()) {
            return 0;
        }

        int count = notifications.size();

        // Extract first bot name for summary
        String firstNotif = notifications.get(0).toString();
        String firstBot = firstNotif.split(" ")[1]; // Extract bot name

        // Send summarized notification
        String summary;
        if (count == 1) {
            summary = String.format("Summarized Push Notification: %s interacted with your posts", firstBot);
        } else {
            summary = String.format("Summarized Push Notification: Bot %s and %d others interacted with your posts",
                    firstBot, count - 1);
        }

        // In production, this would call FCM/APNS
        log.info("📱 {}", summary);
        System.out.println(summary);

        // Clear the pending notifications list
        redisTemplate.delete(pendingKey);

        // Remove user from pending set
        redisTemplate.opsForSet().remove(ALL_USERS_WITH_PENDING, userId.toString());

        return count;
    }

    /**
     * Utility method to manually trigger sweep (for testing)
     */
    public void triggerManualSweep() {
        log.info("Manual sweep triggered");
        sweepPendingNotifications();
    }
}
