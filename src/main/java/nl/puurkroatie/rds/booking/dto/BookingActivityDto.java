package nl.puurkroatie.rds.booking.dto;

import com.fasterxml.jackson.annotation.JsonCreator;
import nl.puurkroatie.rds.common.Default;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.UUID;

public class BookingActivityDto {

    private UUID bookingActivityId;

    @NotNull
    private UUID bookingId;
    @NotNull
    private UUID activityId;

    private String activityName;
    private String activityType;

    @NotNull
    private LocalDate activityDate;
    @NotNull
    private LocalTime fromTime;
    @NotNull
    private LocalTime untilTime;
    private String meetingPoint;
    private BigDecimal totalPrice;
    private LocalDateTime createdAt;
    private UUID createdBy;
    private LocalDateTime modifiedAt;
    private UUID modifiedBy;
    private UUID tenantOrganization;
    /** Alleen-lezen: staat de activiteit van deze regel in de lijst? */
    private Boolean activityListed;

    @Default
    public BookingActivityDto(UUID bookingActivityId, UUID bookingId, UUID activityId,
                              String activityName, String activityType,
                              LocalDate activityDate, LocalTime fromTime, LocalTime untilTime,
                              String meetingPoint, BigDecimal totalPrice,
                              LocalDateTime createdAt, UUID createdBy,
                              LocalDateTime modifiedAt, UUID modifiedBy,
                              UUID tenantOrganization, Boolean activityListed) {
        this.bookingActivityId = bookingActivityId;
        this.bookingId = bookingId;
        this.activityId = activityId;
        this.activityName = activityName;
        this.activityType = activityType;
        this.activityDate = activityDate;
        this.fromTime = fromTime;
        this.untilTime = untilTime;
        this.meetingPoint = meetingPoint;
        this.totalPrice = totalPrice;
        this.createdAt = createdAt;
        this.createdBy = createdBy;
        this.modifiedAt = modifiedAt;
        this.modifiedBy = modifiedBy;
        this.tenantOrganization = tenantOrganization;
        this.activityListed = activityListed;
    }

    @JsonCreator
    public BookingActivityDto(UUID bookingActivityId, UUID bookingId, UUID activityId,
                              String activityName, String activityType,
                              LocalDate activityDate, LocalTime fromTime, LocalTime untilTime,
                              String meetingPoint, BigDecimal totalPrice,
                              LocalDateTime createdAt, UUID createdBy,
                              LocalDateTime modifiedAt, UUID modifiedBy) {
        this.bookingActivityId = bookingActivityId;
        this.bookingId = bookingId;
        this.activityId = activityId;
        this.activityName = activityName;
        this.activityType = activityType;
        this.activityDate = activityDate;
        this.fromTime = fromTime;
        this.untilTime = untilTime;
        this.meetingPoint = meetingPoint;
        this.totalPrice = totalPrice;
        this.createdAt = createdAt;
        this.createdBy = createdBy;
        this.modifiedAt = modifiedAt;
        this.modifiedBy = modifiedBy;
    }

    public UUID getBookingActivityId() {
        return bookingActivityId;
    }

    public UUID getBookingId() {
        return bookingId;
    }

    public UUID getActivityId() {
        return activityId;
    }

    public String getActivityName() {
        return activityName;
    }

    public String getActivityType() {
        return activityType;
    }

    public LocalDate getActivityDate() {
        return activityDate;
    }

    public LocalTime getFromTime() {
        return fromTime;
    }

    public LocalTime getUntilTime() {
        return untilTime;
    }

    public String getMeetingPoint() {
        return meetingPoint;
    }

    public BigDecimal getTotalPrice() {
        return totalPrice;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public UUID getCreatedBy() {
        return createdBy;
    }

    public LocalDateTime getModifiedAt() {
        return modifiedAt;
    }

    public UUID getModifiedBy() {
        return modifiedBy;
    }

    public UUID getTenantOrganization() {
        return tenantOrganization;
    }

    public Boolean getActivityListed() {
        return activityListed;
    }
}
