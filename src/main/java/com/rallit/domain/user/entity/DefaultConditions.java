package com.rallit.domain.user.entity;

import com.rallit.domain.match.enums.MatchType;
import com.rallit.global.entity.BaseEntity;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.HashSet;
import java.util.Set;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "user_default_conditions")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DefaultConditions extends BaseEntity {
  @Id
  private Long userId;

  @ElementCollection
  @CollectionTable(name = "user_default_match_type", joinColumns = @JoinColumn(name = "user_id"))
  @Enumerated(EnumType.STRING)
  @Column(name = "match_type", nullable = false, length = 30)
  private Set<MatchType> matchTypes = new HashSet<>();

  @Column(nullable = false)
  private boolean sameGenderOnly;

  @Column(precision = 2, scale = 1)
  private BigDecimal minNtrp;

  @Column(precision = 2, scale = 1)
  private BigDecimal maxNtrp;

  public DefaultConditions(Long userId) {
    this.userId = userId;
  }

  public void replace(
      Set<MatchType> matchTypes, boolean sameGenderOnly, BigDecimal minNtrp, BigDecimal maxNtrp) {
    this.matchTypes.clear();
    this.matchTypes.addAll(matchTypes);
    this.sameGenderOnly = sameGenderOnly;
    this.minNtrp = minNtrp;
    this.maxNtrp = maxNtrp;
  }
}
