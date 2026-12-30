package com.flickzz.desk.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

@Entity
@Table(name = "FD_REQUIREMENT_OPENING_SKILL_MAPPING", uniqueConstraints = {
        @UniqueConstraint(name = "UQ_REQUIREMENT_OPENING_SKILL",
                columnNames = {"OPENING_ID", "SKILL_ID"})
})
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@ToString(exclude = {"opening", "skill"})
public class RequirementOpeningSkillMapping {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "requirementOpeningSkillGen")
    @SequenceGenerator(name = "requirementOpeningSkillGen",
            sequenceName = "REQUIREMENT_OPENING_SKILL_SEQ", allocationSize = 1)
    @Column(name = "OPENING_SKILL_ID", nullable = false)
    private Long openingSkillId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "OPENING_ID", nullable = false,
            foreignKey = @ForeignKey(name = "FK_REQUIREMENT_OPENING_SKILL_OPENING"))
    private RequirementOpening opening;

    @ManyToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "SKILL_ID", nullable = true,
            foreignKey = @ForeignKey(name = "FK_REQUIREMENT_OPENING_SKILL_SKILL"))
    private SkillMaster skill;

    @Column(name = "SKILL_NAME", nullable = false, length = 100)
    private String skillName;
}
