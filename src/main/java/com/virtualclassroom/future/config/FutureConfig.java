package com.virtualclassroom.future.config;

import com.virtualclassroom.future.model.LiveSession;
import com.virtualclassroom.future.repository.LiveSessionRepository;
import com.virtualclassroom.model.enums.Role;
import com.virtualclassroom.repository.SubjectRepository;
import com.virtualclassroom.repository.UserRepository;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

@Configuration
@EnableScheduling
public class FutureConfig {

    /**
     * Separate high-priority SecurityFilterChain for PWA static manifest/service-worker
     * without modifying the existing SecurityConfig.java.
     */
    @Bean
    @Order(1)
    public SecurityFilterChain futurePwaSecurityFilterChain(HttpSecurity http) throws Exception {
        http
            .securityMatcher("/future-pwa/**", "/api/v1/health")
            .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
            .csrf(csrf -> csrf.disable());
        return http.build();
    }

    @Component
    public static class FutureDataSeeder {

        private final LiveSessionRepository liveSessionRepository;
        private final SubjectRepository subjectRepository;
        private final UserRepository userRepository;

        public FutureDataSeeder(LiveSessionRepository liveSessionRepository,
                                SubjectRepository subjectRepository,
                                UserRepository userRepository) {
            this.liveSessionRepository = liveSessionRepository;
            this.subjectRepository = subjectRepository;
            this.userRepository = userRepository;
        }

        @EventListener(ApplicationReadyEvent.class)
        public void seedLiveSessions() {
            if (liveSessionRepository.count() > 0) {
                return;
            }
            var subjects = subjectRepository.findAll();
            var faculty = userRepository.findByRoleOrderByFullNameAsc(Role.FACULTY);
            if (subjects.isEmpty() || faculty.isEmpty()) {
                return;
            }
            LiveSession s1 = new LiveSession();
            s1.setTitle("Live Doubt Clinic: Balanced Trees & AVL Rotations");
            s1.setDescription("Interactive live walkthrough + Q&A whiteboard session.");
            s1.setSubject(subjects.get(0));
            s1.setHost(faculty.get(0));
            s1.setScheduledAt(LocalDateTime.now().plusDays(1).withHour(18).withMinute(0));
            s1.setDurationMinutes(60);
            s1.setMeetingRoomUrl("https://meet.jit.si/VirtualClassroom-" + subjects.get(0).getCode());
            liveSessionRepository.save(s1);
        }
    }
}
