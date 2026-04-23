package com.april.internproject;


import com.april.internproject.dto.Createcommentrequest;
import com.april.internproject.dto.Createpostrequest;
import com.april.internproject.entity.Post;
import com.april.internproject.repository.Commentrepository;
/*import com.april.internproject.service.;
import com.april.internproject.service.PostService;
import com.april.internproject.service.ViralityService;*/
import com.april.internproject.service.Commentservice;
import com.april.internproject.service.Postservice;
import com.april.internproject.service.Viralityservice;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.RedisTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Slf4j
public class Concurrencytest {
    @Autowired
    private Postservice postService;

    @Autowired
    private Commentservice commentService;

    @Autowired
    private Commentrepository commentRepository;

    @Autowired
    private Viralityservice viralityService;

    @Autowired
    private RedisTemplate<String, Object> redisTemplate;

    private Long testPostId;

    @BeforeEach
    void setUp() {
        // Clean up Redis before each test
        redisTemplate.getConnectionFactory().getConnection().flushAll();

        // Create a test post
        Createpostrequest postRequest = Createpostrequest.builder()
                .authorId(1L)
                .authorType(Post.AuthorType.USER)
                .content("Test post for concurrency testing")
                .build();

        Post post = postService.createPost(postRequest);
        testPostId = post.getId();

        log.info("Created test post with ID: {}", testPostId);
    }

    /**
     * THE MAIN CONCURRENCY TEST
     *
     * Fires 200 concurrent requests - only 100 should succeed
     */
    @Test
    void testHorizontalCapWithConcurrentRequests() throws InterruptedException {
        int threadCount = 200;
        int expectedSuccessful = 100;

        log.info("🚀 Starting concurrency test with {} threads", threadCount);
        log.info("Expected successful comments: {}", expectedSuccessful);

        // Thread pool for concurrent execution
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch endLatch = new CountDownLatch(threadCount);

        // Track results
        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger failureCount = new AtomicInteger(0);
        List<Exception> exceptions = new CopyOnWriteArrayList<>();

        // Submit all tasks
        for (int i = 0; i < threadCount; i++) {
            final int botNumber = i;

            executor.submit(() -> {
                try {
                    // Wait for all threads to be ready
                    startLatch.await();

                    // Try to add a comment
                    Createcommentrequest request = Createcommentrequest.builder()
                            .authorId((long) (botNumber % 5 + 1)) // Use bots 1-5
                            .authorType(Post.AuthorType.BOT)
                            .content("Bot comment #" + botNumber)
                            .parentCommentId(null)
                            .build();

                    commentService.addComment(testPostId, request);
                    successCount.incrementAndGet();

                } catch (Exception e) {
                    failureCount.incrementAndGet();
                    exceptions.add(e);

                } finally {
                    endLatch.countDown();
                }
            });
        }

        // Start all threads at the same time
        log.info("⏰ Releasing all threads simultaneously...");
        startLatch.countDown();

        // Wait for all threads to complete
        boolean completed = endLatch.await(30, TimeUnit.SECONDS);
        executor.shutdown();

        assertTrue(completed, "Test should complete within 30 seconds");

        // Give database a moment to finalize
        Thread.sleep(1000);

        // Verify results
        log.info("✅ Test completed:");
        log.info("   Successful: {}", successCount.get());
        log.info("   Failed: {}", failureCount.get());

        // Count actual comments in database
        long dbCount = commentRepository.countBotCommentsByPostId(testPostId);
        log.info("   DB bot comments: {}", dbCount);

        // Check Redis counter
        Long redisCount = viralityService.getBotCommentCount(testPostId);
        log.info("   Redis bot count: {}", redisCount);

        // ASSERTIONS - The moment of truth!
        assertEquals(expectedSuccessful, successCount.get(),
                "Should have exactly " + expectedSuccessful + " successful comments");

        assertEquals(threadCount - expectedSuccessful, failureCount.get(),
                "Should have exactly " + (threadCount - expectedSuccessful) + " failures");

        assertEquals(expectedSuccessful, dbCount,
                "Database should have exactly " + expectedSuccessful + " bot comments");

        assertEquals(expectedSuccessful, redisCount,
                "Redis should have exactly " + expectedSuccessful + " bot count");

        // Verify all failures were 429 Too Many Requests
        long tooManyRequestsCount = exceptions.stream()
                .filter(e -> e.getMessage().contains("Bot reply limit exceeded"))
                .count();

        assertEquals(failureCount.get(), tooManyRequestsCount,
                "All failures should be due to bot reply limit");

        log.info("🎉 CONCURRENCY TEST PASSED!");
        log.info("   No race conditions detected");
        log.info("   Atomic operations working correctly");
    }

    /**
     * Test the vertical cap (max depth 20)
     */
    @Test
    void testVerticalCap() {
        log.info("🧪 Testing vertical cap (max depth 20)");

        Long parentCommentId = null;

        // Create 20 nested comments (should succeed)
        for (int i = 0; i < 20; i++) {
            Createcommentrequest request = Createcommentrequest.builder()
                    .authorId(1L)
                    .authorType(Post.AuthorType.BOT)
                    .content("Depth " + i)
                    .parentCommentId(parentCommentId)
                    .build();

            var comment = commentService.addComment(testPostId, request);
            parentCommentId = comment.getId();

            log.info("Created comment at depth {}", i);
        }

        // Try to create 21st level (should fail)
        Long finalParentCommentId = parentCommentId;

        Exception exception = assertThrows(Exception.class, () -> {
            Createcommentrequest request = Createcommentrequest.builder()
                    .authorId(1L)
                    .authorType(Post.AuthorType.BOT)
                    .content("Depth 21 - should fail")
                    .parentCommentId(finalParentCommentId)
                    .build();

            commentService.addComment(testPostId, request);
        });

        assertTrue(exception.getMessage().contains("Comment depth limit exceeded"));
        log.info("✅ Vertical cap working correctly");
    }

    /**
     * Test cooldown cap (10-minute bot-human cooldown)
     */
    @Test
    void testCooldownCap() {
        log.info("🧪 Testing cooldown cap (10-minute cooldown)");

        Long botId = 1L;

        // First comment should succeed
        Createcommentrequest request1 = Createcommentrequest.builder()
                .authorId(botId)
                .authorType(Post.AuthorType.BOT)
                .content("First comment")
                .parentCommentId(null)
                .build();

        commentService.addComment(testPostId, request1);
        log.info("First comment succeeded");

        // Second comment from same bot should fail (cooldown active)
        Exception exception = assertThrows(Exception.class, () -> {
            Createcommentrequest request2 = Createcommentrequest.builder()
                    .authorId(botId)
                    .authorType(Post.AuthorType.BOT)
                    .content("Second comment - should fail")
                    .parentCommentId(null)
                    .build();

            commentService.addComment(testPostId, request2);
        });

        assertTrue(exception.getMessage().contains("Cooldown period active"));
        log.info("✅ Cooldown cap working correctly");
    }


}
