package com.flickzz.desk.model;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

@Entity
@Table(name = "FD_REQUIREMENT_RESOURCE_PROPOSAL")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RequirementResourceProposal {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "requirementResourceProposalGen")
    @SequenceGenerator(name = "requirementResourceProposalGen",
            sequenceName = "REQUIREMENT_RESOURCE_PROPOSAL_SEQ", allocationSize = 1)
    @Column(name = "PROPOSAL_ID", nullable = false)
    private Long proposalId;

    @ManyToOne
    @JoinColumn(name = "REQUIREMENT_ID", nullable = false)
    private RequirementMaster requirement;

    @Column(name = "OPENING_ID", nullable = false)
    private Long openingId;

    @Column(name = "REQUIREMENT_ORG_ID", nullable = false)
    private Long requirementOrgId;

    @Column(name = "PARTNER_ORG_ID", nullable = false)
    private Long partnerOrgId;

    @Column(name = "PARTNER_AGENT_ID", nullable = false)
    private Long partnerAgentId;

    @Column(name = "IS_MATCH", nullable = false)
    private Boolean matches;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "PROPOSAL_DETAILS", columnDefinition = "jsonb", nullable = false)
    private String proposalDetails;

    @Builder.Default
    @Column(name = "IS_ACTIVE", nullable = false)
    private Boolean isActive = true;

    @Builder.Default
    @Column(name = "CREATED_BY", nullable = false)
    private Long createdBy = 0L;

    @Column(name = "UPDATED_BY")
    private Long updatedBy;

    @Builder.Default
    @Column(name = "IS_CREATOR_ADMIN", nullable = false)
    private Boolean isCreatorAdmin = false;

    @Builder.Default
    @Column(name = "IS_UPDATER_ADMIN", nullable = false)
    private Boolean isUpdaterAdmin = false;

    @Column(name = "CREATED_AT", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_AT", nullable = false)
    private LocalDateTime updatedAt;

    @jakarta.persistence.PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @jakarta.persistence.PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }
}
