package com.virtualclassroom.future.model;

import com.virtualclassroom.model.User;
import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "live_attendance",
       uniqueConstraints = @UniqueConstraint(columnNames = {"session_id", "student_id"}))
public class AttendanceRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "session_id", nullable = false)
    private LiveSession session;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "student_id", nullable = false)
    private User student;

    @Column(nullable = false)
    private LocalDateTime joinedAt = LocalDateTime.now();

    public AttendanceRecord() {}

    public AttendanceRecord(LiveSession session, User student) {
        this.session = session;
        this.student = student;
        this.joinedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public LiveSession getSession() { return session; }
    public User getStudent() { return student; }
    public LocalDateTime getJoinedAt() { return joinedAt; }
}
