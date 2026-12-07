package com.inventiq.repository;

import com.inventiq.entity.Product;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProductRepository extends JpaRepository<Product, String> {
    List<Product> findAllByUser_Id(String userId, Sort sort);
    List<Product> findAllByUser_IdOrderByCreatedAtDesc(String userId);
    Optional<Product> findByIdAndUser_Id(String id, String userId);
    Optional<Product> findByUser_IdAndSkuIgnoreCase(String userId, String sku);
    boolean existsByUser_IdAndSkuIgnoreCase(String userId, String sku);
    boolean existsByUser_IdAndSkuIgnoreCaseAndIdNot(String userId, String sku, String id);
    boolean existsByUser_IdAndImage(String userId, String image);

    @Query("""
        SELECT p FROM Product p
        WHERE p.user.id = :userId
          AND (:category IS NULL OR :category = '' OR LOWER(p.category) = LOWER(:category))
          AND (:status IS NULL OR :status = '' OR LOWER(p.status) = LOWER(:status))
          AND (:search IS NULL OR :search = '' OR LOWER(p.name) LIKE LOWER(CONCAT('%', :search, '%'))
               OR LOWER(p.sku) LIKE LOWER(CONCAT('%', :search, '%'))
               OR LOWER(p.category) LIKE LOWER(CONCAT('%', :search, '%')))
        """)
    List<Product> searchProducts(
            @Param("userId") String userId,
            @Param("search") String search,
            @Param("category") String category,
            @Param("status") String status,
            Sort sort);

    void deleteAllByIdInAndUser_Id(List<String> ids, String userId);
}
