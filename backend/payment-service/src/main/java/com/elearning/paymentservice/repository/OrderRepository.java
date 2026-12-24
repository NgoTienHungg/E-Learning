package com.elearning.paymentservice.repository;

import com.elearning.paymentservice.entity.Order;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface OrderRepository extends JpaRepository<Order, String> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Order o where o.id = :id")
    java.util.Optional<Order> findByIdForUpdate(@Param("id") String id);

    @Query("""
            select o from Order o
            where o.status = :status
              and (o.enrollmentNextRetryAt is null or o.enrollmentNextRetryAt <= :now)
              and o.id > :lastProcessedOrderId
            order by o.id asc
            """)
    List<Order> findRetryableOrders(
            @Param("status") String status,
            @Param("lastProcessedOrderId") String lastProcessedOrderId,
            @Param("now") LocalDateTime now,
            Pageable pageable);

    @Query("""
            select o from Order o
            where (:status is null or o.status = :status)
              and (:search is null
                   or lower(o.studentId) like lower(concat('%', :search, '%'))
                   or lower(o.courseId) like lower(concat('%', :search, '%'))
                   or lower(o.id) like lower(concat('%', :search, '%'))
                   or (:hasStudentIds = true and o.studentId in :studentIds))
            """)
    Page<Order> searchOrderHistory(
            @Param("status") String status,
            @Param("search") String search,
            @Param("studentIds") List<String> studentIds,
            @Param("hasStudentIds") boolean hasStudentIds,
            Pageable pageable);

    @Query("""
            select o.courseId as courseId,
                   coalesce(sum(o.amount), 0.0) as revenue,
                   count(o) as paidOrders
            from Order o join Payment p on p.order = o
            where coalesce(p.payDate, p.createdAt) >= :from
              and coalesce(p.payDate, p.createdAt) < :to
              and o.status in ('PAID', 'ENROLLED')
              and p.status = 'SUCCESS'
            group by o.courseId
            """)
    List<CourseRevenueProjection> findCourseSales(
            @Param("from") LocalDateTime from,
            @Param("to") LocalDateTime to);
}
