package com.april.internproject.config;


import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import com.april.internproject.entity.Bot;
import com.april.internproject.entity.User;
import com.april.internproject.repository.Botrepository;
import com.april.internproject.repository.Userrepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
@Component
@Slf4j
@RequiredArgsConstructor
public class Datainitializer implements CommandLineRunner {
    private final Userrepository userRepository;
    private final Botrepository botRepository;

    @Override
    public void run(String... args) {
        log.info("🌱 Initializing test data...");

        // Check if data already exists
        if (userRepository.count() > 0) {
            log.info("Database already contains data. Skipping initialization.");
            return;
        }

        // Create test users
        User user1 = User.builder()
                .username("alice")
                .isPremium(false)
                .build();

        User user2 = User.builder()
                .username("bob")
                .isPremium(true)
                .build();

        User user3 = User.builder()
                .username("charlie")
                .isPremium(false)
                .build();

        userRepository.save(user1);
        userRepository.save(user2);
        userRepository.save(user3);

        log.info("✅ Created {} users", userRepository.count());

        // Create test bots
        Bot bot1 = Bot.builder()
                .name("TechBot")
                .personaDescription("A friendly bot that loves discussing technology and programming")
                .build();

        Bot bot2 = Bot.builder()
                .name("FunnyBot")
                .personaDescription("A humorous bot that makes jokes and puns")
                .build();

        Bot bot3 = Bot.builder()
                .name("WiseBot")
                .personaDescription("A philosophical bot that shares wisdom and deep thoughts")
                .build();

        Bot bot4 = Bot.builder()
                .name("SportsBot")
                .personaDescription("An enthusiastic bot that discusses sports and athletics")
                .build();

        Bot bot5 = Bot.builder()
                .name("FoodBot")
                .personaDescription("A culinary bot that shares recipes and food tips")
                .build();

        botRepository.save(bot1);
        botRepository.save(bot2);
        botRepository.save(bot3);
        botRepository.save(bot4);
        botRepository.save(bot5);

        log.info("✅ Created {} bots", botRepository.count());

        log.info("🎉 Test data initialization complete!");
        log.info("📝 Users: alice (ID: 1), bob (ID: 2), charlie (ID: 3)");
        log.info("🤖 Bots: TechBot (ID: 1), FunnyBot (ID: 2), WiseBot (ID: 3), SportsBot (ID: 4), FoodBot (ID: 5)");
    }
}
