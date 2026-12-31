package com.rallit.domain.user.repository;

import com.rallit.domain.user.entity.User;
import com.rallit.domain.user.enums.UserStatus;
import com.rallit.domain.user.enums.PreferredTimeSlot;
import jakarta.persistence.LockModeType;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface UserRepository extends JpaRepository<User, Long> {
  String PROPOSAL_CANDIDATE_FILTER = """
      where u.status = :status and u.proposalEnabled = true and u.id <> :viewerId
      and u.preferredTimeSlots is not empty and u.preferredMatchTypes is not empty
      and (:anyNtrp = true or (u.ntrp >= :minNtrp and u.ntrp <= :maxNtrp))
      and (:anyArea = true or exists (
        select a from User candidate join candidate.activityAreas a
        where candidate.id = u.id and a.code in :areaCodes))
      and (:anyTimeSlot = true or exists (
        select t from User candidate join candidate.preferredTimeSlots t
        where candidate.id = u.id and t in :timeSlots))
      """;

  default Optional<User> findOnboardedById(Long id) {
    return findById(id).filter(User::isOnboardingCompleted);
  }

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select u from User u where u.id = :id")
  Optional<User> findByIdForUpdate(@Param("id") Long id);

  @Query(value = "select u.* from users u where u.email_key = lower(:email)", nativeQuery = true)
  Optional<User> findByEmailKey(@Param("email") String email);

  @Query(value = """
      select exists (select 1 from users where lower(nickname) = lower(:nickname) and id <> :userId)
      """, nativeQuery = true)
  boolean isNicknameTakenByAnotherUser(@Param("nickname") String nickname, @Param("userId") Long userId);

  @Transactional(readOnly = true)
  @Query("select u.profileImageKey from User u where u.id = :id and u.status <> :excludedStatus")
  Optional<String> findProfileImageKey(@Param("id") Long id, @Param("excludedStatus") UserStatus excludedStatus);

  @Query(value = "select u from User u " + PROPOSAL_CANDIDATE_FILTER + "order by u.id desc",
      countQuery = "select count(u) from User u " + PROPOSAL_CANDIDATE_FILTER)
  Page<User> findProposalCandidates(
      @Param("status") UserStatus status, @Param("viewerId") Long viewerId,
      @Param("anyNtrp") boolean anyNtrp, @Param("minNtrp") BigDecimal minNtrp,
      @Param("maxNtrp") BigDecimal maxNtrp,
      @Param("anyArea") boolean anyArea, @Param("areaCodes") Collection<String> areaCodes,
      @Param("anyTimeSlot") boolean anyTimeSlot,
      @Param("timeSlots") Collection<PreferredTimeSlot> timeSlots, Pageable pageable);

  @Query("""
      select distinct u from User u
      left join fetch u.activityAreas
      left join fetch u.preferredTimeSlots
      where u.id in :ids
      """)
  List<User> findAllWithAreasAndTimeSlotsByIdIn(@Param("ids") Collection<Long> ids);
}
