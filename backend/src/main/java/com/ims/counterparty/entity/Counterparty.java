package com.ims.counterparty.entity;

import com.ims.global.common.BaseTimeEntity;
import com.ims.user.entity.User;
import jakarta.persistence.*;
import lombok.*;

/**
 * Counterparty는 회사가 가진 파트너 목록의 한 줄
 */
@Entity
@Table(name = "counterparties",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_counterparties_owner_name", columnNames = {"owner_id", "name"}),
                @UniqueConstraint(name = "uk_counterparties_owner_linked", columnNames = {"owner_id", "linked_user_id"})
        })
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Builder
public class Counterparty extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 목록 주인 */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "owner_id", nullable = false)
    private User owner;

    /** 주인이 부르는 이름 */
    @Column(nullable = false)
    private String name;

    /** 계정으로 연결할 회사. 수락된 Partnership이 함께 있어야 연결됨 상태 */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "linked_user_id")
    private User linkedUser;

    public void rename(String name) {
        this.name = name;
    }

    public void linkTo(User user) {
        this.linkedUser = user;
    }
}
