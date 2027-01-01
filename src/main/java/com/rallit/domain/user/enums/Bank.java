package com.rallit.domain.user.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum Bank {
  KOOKMIN("국민은행"),
  NONGHYUP("농협은행"),
  SHINHAN("신한은행"),
  KAKAO_BANK("카카오뱅크"),
  IBK("기업은행"),
  WOORI("우리은행"),
  HANA("하나은행"),
  TOSS_BANK("토스뱅크"),
  K_BANK("케이뱅크"),
  SC_FIRST("SC제일은행"),
  IM_BANK("iM뱅크"),
  BUSAN("부산은행"),
  KYONGNAM("경남은행"),
  GWANGJU("광주은행"),
  JEONBUK("전북은행"),
  JEJU("제주은행"),
  SUHYUP("수협은행"),
  SAEMAUL("새마을금고"),
  SHINHYUP("신협"),
  POST_OFFICE("우체국");

  private final String displayName;
}
