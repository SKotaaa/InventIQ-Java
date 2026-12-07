package com.inventiq.repository;

import com.inventiq.entity.Activity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ActivityRepository extends JpaRepository<Activity, String> {
    List<Activity> findAllByUser_IdOrderByTimestampDesc(String userId);
    Optional<Activity> findByIdAndUser_Id(String id, String userId);

    @Query("""
        SELECT a FROM Activity a
        WHERE a.user.id = :userId
          AND (:search IS NULL OR :search = ''
               OR LOWER(a.title) LIKE LOWER(CONCAT('%', :search, '%'))
               OR LOWER(a.description) LIKE LOWER(CONCAT('%', :search, '%'))
               OR LOWER(a.type) LIKE LOWER(CONCAT('%', :search, '%')))
        ORDER BY a.timestamp DESC
        """)
    List<Activity> searchByUser(@Param("userId") String userId, @Param("search") String search);

    void deleteAllByIdInAndUser_Id(List<String> ids, String userId);
    void deleteAllByUser_Id(String userId);
}
