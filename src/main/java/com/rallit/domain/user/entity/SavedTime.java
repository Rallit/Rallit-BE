package com.rallit.domain.user.entity;

import com.rallit.global.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "user_saved_time")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SavedTime extends BaseEntity {
  public static final int MAX_PER_USER = 4;

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "user_id", nullable = false, updatable = false)
  private User user;

  @Column(nullable = false, updatable = false)
  private int startMinute;

  @Column(nullable = false, updatable = false)
  private int endMinute;

  public SavedTime(User user, int startMinute, int endMinute) {
    this.user = user;
    this.startMinute = startMinute;
    this.endMinute = endMinute;
  }

  public boolean isSameRange(int startMinute, int endMinute) {
    return this.startMinute == startMinute && this.endMinute == endMinute;
  }
}
