package com.flickzz.desk.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

@Entity
@Table(name = "FD_REQUIREMENT_SKILL_MAPPING", uniqueConstraints = {
        @UniqueConstraint(name = "UQ_REQUIREMENT_SKILL", columnNames = {"REQUIREMENT_ID", "SKILL_ID"})
})
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@ToString(exclude = {"requirement", "skill"})
public class RequirementSkillMapping {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "requirementSkillGen")
    @SequenceGenerator(name = "requirementSkillGen", sequenceName = "REQUIREMENT_SKILL_SEQ", allocationSize = 1)
    @Column(name = "REQUIREMENT_SKILL_ID", nullable = false)
    private Long requirementSkillId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "REQUIREMENT_ID", nullable = false,
            foreignKey = @ForeignKey(name = "FK_REQUIREMENT_SKILL_REQUIREMENT"))
    private RequirementMaster requirement;

    @ManyToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "SKILL_ID", nullable = true,
            foreignKey = @ForeignKey(name = "FK_REQUIREMENT_SKILL_SKILL"))
    private SkillMaster skill;

    @Column(name = "SKILL_NAME", nullable = false, length = 100)
    private String skillName;
}
