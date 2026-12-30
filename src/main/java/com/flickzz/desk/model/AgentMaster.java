package com.flickzz.desk.model;

import com.fasterxml.jackson.annotation.JsonBackReference;
import com.fasterxml.jackson.annotation.JsonManagedReference;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@ToString(exclude = {"calendarMaster", "agentSkillsMappings", "organization"})
@Table(name = "FD_AGENT_MASTER", uniqueConstraints = {
        @UniqueConstraint(name = "UQ_FD_AGENT_USER_COMPANY", columnNames = {"USER_ID", "COMPANY_ID"})})
public class AgentMaster {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "agentGen")
    @SequenceGenerator(name = "agentGen", sequenceName = "AGENT_SEQ", allocationSize = 1)
    @Column(name = "AGENT_ID", unique = true, nullable = false)
    private Long agentId;

    @Column(name = "AGENT_NAME", nullable = false, length = 255)
    private String agentName;

    @Column(name = "MAIL_ID", nullable = false, length = 100)
    private String mailId;

    @Column(name = "ACCESS_ID", length = 100)
    private String accessId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "USER_ID", nullable = false, foreignKey = @ForeignKey(name = "FK_AGENT_USER"))
    @JsonBackReference("user-agents")
    private User user;

    @ManyToOne
    @JoinColumn(name = "COMPANY_ID", foreignKey = @ForeignKey(name = "FK_AGENT_COMPANY"), nullable = false)
    private CompanyMaster organization;

    @ManyToOne
    @JoinColumn(name = "CALENDAR_ID", foreignKey = @ForeignKey(name = "FK_AGENT_CALENDAR"))
    private CalendarMaster calendarMaster;

    @Column(name = "DAILY_CAPACITY_HOURS")
    private BigDecimal dailyCapacity;

    @Builder.Default
    @Column(name = "IS_ACTIVE")
    private Boolean isActive = true;

    @Builder.Default
    @Column(name = "CENTRALIZED_ACCESS", nullable = false)
    private Boolean centralizedAccess = false;

    @Column(name = "CREATED_BY", nullable = false)
    private Long createdBy;

    @Column(name = "UPDATED_BY")
    private Long updatedBy;

    @Column(name = "IS_CREATOR_ADMIN", nullable = false)
    private Boolean isCreatorAdmin;

    @Builder.Default
    @Column(name = "IS_UPDATER_ADMIN")
    private Boolean isUpdaterAdmin = false;

    @OneToMany(mappedBy = "agent", cascade = CascadeType.ALL, orphanRemoval = true)
    @JsonManagedReference
    private List<AgentSkillsMapping> agentSkillsMappings;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ROLE_ID", foreignKey = @ForeignKey(name = "FK_AGENT_ORGANIZATION_ROLE"))
    private RoleMaster organizationRole;

    @Column(name = "CREATED_AT")
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;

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
