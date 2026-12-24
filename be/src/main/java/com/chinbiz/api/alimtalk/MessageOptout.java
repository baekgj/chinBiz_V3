package com.chinbiz.api.alimtalk;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * 광고성 문자 수신거부 번호 (운영기획안 7-2 message_optouts).
 *  - AD_SMS(광고성 문자) 발송 시 이 목록의 번호는 발송 제외(SKIP 기록).
 *  - 알리고 080 무료수신거부로 접수된 번호는 알리고 측에서도 차단되며, 본사가 수동 등록/해제할 수 있다.
 */
@Entity
@Table(name = "message_optout", uniqueConstraints = @UniqueConstraint(name = "uk_message_optout_phone", columnNames = "phone"))
public class MessageOptout {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "phone", length = 20, nullable = false) private String phone;   // 숫자만
    @Column(name = "source", length = 20) private String source;                   // ADMIN / 080 / USER
    @Column(name = "memo", length = 200) private String memo;
    @Column(name = "created_by", length = 50) private String createdBy;
    @Column(name = "created_at", nullable = false, updatable = false) private LocalDateTime createdAt;

    @PrePersist void pre() { createdAt = LocalDateTime.now(); }

    public Long getId() { return id; }
    public String getPhone() { return phone; }
    public void setPhone(String v) { phone = v; }
    public String getSource() { return source; }
    public void setSource(String v) { source = v; }
    public String getMemo() { return memo; }
    public void setMemo(String v) { memo = v; }
    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String v) { createdBy = v; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
