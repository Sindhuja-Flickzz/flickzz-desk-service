package com.flickzz.desk.model;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

@Entity
@Table(name = "FD_REQUIREMENT_MASTER", uniqueConstraints = {
        @UniqueConstraint(name = "UQ_REQUIREMENT_COMPANY_CODE", columnNames = {"COMPANY_ID", "REQUIREMENT_CODE"})
})
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@ToString(exclude = {"company", "requirementSkills"})
public class RequirementMaster {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "requirementGen")
    @SequenceGenerator(name = "requirementGen", sequenceName = "REQUIREMENT_SEQ", allocationSize = 1)
    @Column(name = "REQUIREMENT_ID", nullable = false)
    private Long requirementId;

    @Column(name = "REQUIREMENT_NAME", nullable = false, length = 25)
    private String requirementName;

    @Column(name = "REQUIREMENT_CODE", nullable = false, length = 25)
    private String requirementCode;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "COMPANY_ID", nullable = false, foreignKey = @ForeignKey(name = "FK_REQUIREMENT_COMPANY"))
    private CompanyMaster company;

    @Column(name = "MINIMUM_EXPERIENCE", nullable = false)
    private Integer minimumExperience;

    @Column(name = "MAXIMUM_EXPERIENCE")
    private Integer maximumExperience;

    @Column(name = "NUMBER_OF_RESOURCES", nullable = false)
    private Integer numberOfResources;

    @Builder.Default
    @Column(name = "IS_ACTIVE", nullable = false)
    private Boolean isActive = true;

    @Column(name = "CREATED_BY", nullable = false)
    private Long createdBy;

    @Column(name = "UPDATED_BY")
    private Long updatedBy;

    @Column(name = "IS_CREATOR_ADMIN", nullable = false)
    private Boolean isCreatorAdmin;

    @Builder.Default
    @Column(name = "IS_UPDATER_ADMIN", nullable = false)
    private Boolean isUpdaterAdmin = false;

    @Column(name = "CREATED_AT", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_AT", nullable = false)
    private LocalDateTime updatedAt;

    @Builder.Default
    @OneToMany(mappedBy = "requirement", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<RequirementSkillMapping> requirementSkills = new ArrayList<>();

    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }
}
