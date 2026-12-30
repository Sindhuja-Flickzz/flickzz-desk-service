package com.flickzz.desk.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "FD_REQUIREMENT_OPENING")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@ToString(exclude = {"requirement", "openingSkills"})
public class RequirementOpening {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "requirementOpeningGen")
    @SequenceGenerator(name = "requirementOpeningGen", sequenceName = "REQUIREMENT_OPENING_SEQ", allocationSize = 1)
    @Column(name = "OPENING_ID", nullable = false)
    private Long openingId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "REQUIREMENT_ID", nullable = false,
            foreignKey = @ForeignKey(name = "FK_REQUIREMENT_OPENING_REQUIREMENT"))
    private RequirementMaster requirement;

    @Column(name = "DESIGNATION", nullable = false, length = 100)
    private String designation;

    @Column(name = "YEARS_OF_EXPERIENCE", nullable = false)
    private Integer yearsOfExperience;

    @Column(name = "REQUIRED_RESOURCE_COUNT", nullable = false)
    private Integer requiredResourceCount;

    @Column(name = "PERSON_RESPONSIBLE_AGENT_ID")
    private Long personResponsibleAgentId;

    @Builder.Default
    @OneToMany(mappedBy = "opening", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<RequirementOpeningSkillMapping> openingSkills = new ArrayList<>();
}
