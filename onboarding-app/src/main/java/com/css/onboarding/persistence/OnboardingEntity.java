package com.css.onboarding.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

/** The row of V1__create_onboarding.sql plus the V2 people columns. No @GeneratedValue: the id is OnboardingId. */
@Entity
@Table(name = "onboarding")
public class OnboardingEntity {

  @Id
  private UUID id;

  @Column(name = "business_key", nullable = false, unique = true)
  private String businessKey;

  @Column(nullable = false)
  private String status;

  @Column(nullable = false)
  private String title;

  @Column(name = "new_hire_name")
  private String newHireName;

  @Column(name = "position")
  private String position;

  @Column(name = "department")
  private String department;

  @Column(name = "start_date")
  private LocalDate startDate;

  @Column(name = "mentor")
  private String mentor;

  @Column(name = "it_contact")
  private String itContact;

  @Column(name = "created_at", insertable = false, updatable = false)
  private OffsetDateTime createdAt;

  protected OnboardingEntity() {
  }

  public OnboardingEntity(UUID id, String businessKey, String status, String title) {
    this.id = id;
    this.businessKey = businessKey;
    this.status = status;
    this.title = title;
  }

  public UUID getId() { return id; }

  public String getBusinessKey() { return businessKey; }

  public String getStatus() { return status; }

  /** Managed entity: the UPDATE is sent at commit. The policy decides before this is called. */
  public void setStatus(String status) { this.status = status; }

  public String getTitle() { return title; }

  public OffsetDateTime getCreatedAt() { return createdAt; }

  public String getNewHireName() { return newHireName; }

  public String getPosition() { return position; }

  public String getDepartment() { return department; }

  public LocalDate getStartDate() { return startDate; }

  public String getMentor() { return mentor; }

  public String getItContact() { return itContact; }

  /** Set once at register. */
  public void setPeople(String newHireName, String position, String department, LocalDate startDate,
      String mentor, String itContact) {
    this.newHireName = newHireName;
    this.position = position;
    this.department = department;
    this.startDate = startDate;
    this.mentor = mentor;
    this.itContact = itContact;
  }
}
