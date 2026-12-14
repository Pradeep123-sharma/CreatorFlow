package com.autodm.entity;

import com.autodm.enums.DmCardButtonType;
import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(
        name = "dm_card_buttons",
        indexes = {
                @Index(
                        name = "idx_dm_card_buttons_card_pos",
                        columnList = "dm_card_id, position, id"
                )
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DmCardButton {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "dm_card_id", nullable = false)
    private AutomationDmCard dmCard;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "button_type", nullable = false, length = 30)
    private DmCardButtonType buttonType = DmCardButtonType.WEB_URL;

    @Column(name = "title", nullable = false, length = 40)
    private String title;

    @Column(name = "url", length = 2048)
    private String url;

    @Column(name = "payload", length = 1000)
    private String payload;

    @Builder.Default
    @Column(name = "position", nullable = false)
    private int position = 0;
}
