package com.inventiq.repository;

import com.inventiq.entity.Prediction;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PredictionRepository extends JpaRepository<Prediction, String> {
    List<Prediction> findAllByUser_IdOrderByCreatedAtDesc(String userId);
    Optional<Prediction> findByIdAndUser_Id(String id, String userId);
    void deleteAllByUser_Id(String userId);
}
