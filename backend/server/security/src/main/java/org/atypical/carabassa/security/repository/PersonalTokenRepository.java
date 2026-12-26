package org.atypical.carabassa.security.repository;

import org.atypical.carabassa.security.entity.PersonalTokenEntity;
import org.atypical.carabassa.security.entity.UserEntity;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PersonalTokenRepository extends JpaRepository<PersonalTokenEntity, Long> {
    // with the user, because the filter that asks for it is out of any database session
    @EntityGraph(attributePaths = "user")
    Optional<PersonalTokenEntity> findByTokenHash(String tokenHash);
    List<PersonalTokenEntity> findByUserUsernameOrderByIdDesc(String username);
    Optional<PersonalTokenEntity> findByIdAndUserUsername(Long id, String username);
    boolean existsByUserUsernameAndName(String username, String name);
    void deleteByUser(UserEntity user);
}
