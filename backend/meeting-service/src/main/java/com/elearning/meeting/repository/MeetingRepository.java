package com.elearning.meeting.repository;

import com.elearning.meeting.entity.Meeting;
import com.elearning.meeting.enums.MeetingStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface MeetingRepository extends JpaRepository<Meeting, String> {

    @Query("""
            select count(m) from Meeting m
            where m.teacherId = :teacherId and m.status <> :cancelled
              and m.startTime < :endTime and m.endTime > :startTime
            """)
    long countOverlappingMeetings(
            @Param("teacherId") String teacherId,
            @Param("startTime") LocalDateTime startTime,
            @Param("endTime") LocalDateTime endTime,
            @Param("cancelled") MeetingStatus cancelled);

    List<Meeting> findByTeacherIdOrderByStartTimeAsc(String teacherId);

    List<Meeting> findByCourseIdInOrderByStartTimeAsc(Collection<String> courseIds);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select m from Meeting m
            where m.status = :status and m.startTime < :dayEnd and m.endTime > :dayStart
            order by m.startTime
            """)
    List<Meeting> findMeetingsForDay(
            @Param("status") MeetingStatus status,
            @Param("dayStart") LocalDateTime dayStart,
            @Param("dayEnd") LocalDateTime dayEnd);
}
