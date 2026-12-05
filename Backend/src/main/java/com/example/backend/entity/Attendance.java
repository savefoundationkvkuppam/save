package com.example.backend.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "attendances")
public class Attendance {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String meetingDate;
    private String rvColDate;
    private String reason;
    private String otherReason;
    private boolean notConducted;
    private boolean specialMeeting;
private String meetingNumber;
private String venue;
private String startTime;
private String endTime;
private String nextMeetingDate;

@Column(columnDefinition = "TEXT")
private String agenda;
@Column(columnDefinition = "TEXT")
private String discussion;
@Column(columnDefinition = "TEXT")
private String decisions;
    @Column(columnDefinition = "TEXT")
    private String attendedMembers;

    public Attendance() {}

    public Long getId() { return id; }
    public String getMeetingDate() { return meetingDate; }
    public void setMeetingDate(String meetingDate) { this.meetingDate = meetingDate; }
    public String getRvColDate() { return rvColDate; }
    public void setRvColDate(String rvColDate) { this.rvColDate = rvColDate; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
    public String getOtherReason() { return otherReason; }
    public void setOtherReason(String otherReason) { this.otherReason = otherReason; }
    public boolean isNotConducted() { return notConducted; }
    public void setNotConducted(boolean notConducted) { this.notConducted = notConducted; }
    public boolean isSpecialMeeting() { return specialMeeting; }
    public void setSpecialMeeting(boolean specialMeeting) { this.specialMeeting = specialMeeting; }
    public String getAttendedMembers() { return attendedMembers; }
    public void setAttendedMembers(String attendedMembers) { this.attendedMembers = attendedMembers; }
    public String getMeetingNumber() { return meetingNumber; }
public void setMeetingNumber(String v) { this.meetingNumber = v; }
public String getVenue() { return venue; }
public void setVenue(String v) { this.venue = v; }
public String getStartTime() { return startTime; }
public void setStartTime(String v) { this.startTime = v; }
public String getEndTime() { return endTime; }
public void setEndTime(String v) { this.endTime = v; }
public String getNextMeetingDate() { return nextMeetingDate; }
public void setNextMeetingDate(String v) { this.nextMeetingDate = v; }
public String getAgenda() { return agenda; }
public void setAgenda(String v) { this.agenda = v; }
public String getDiscussion() { return discussion; }
public void setDiscussion(String v) { this.discussion = v; }
public String getDecisions() { return decisions; }
public void setDecisions(String v) { this.decisions = v; }
}

