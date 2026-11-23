export type MeetingStatus = 'SCHEDULED' | 'CANCELLED';
export type MeetingNotificationType = 'MEETING_CREATED' | 'MEETING_REMINDER';

export interface Meeting {
  id: string;
  courseId: string;
  courseTitle: string;
  teacherId: string;
  title: string;
  startTime: string;
  endTime: string;
  roomName: string;
  status: MeetingStatus;
}

export interface CreateMeetingRequest {
  courseId: string;
  title: string;
  startTime: string;
  endTime: string;
}

export interface JoinMeetingResponse {
  serverUrl: string;
  roomName: string;
  displayName: string;
  token: string;
}

export interface ParticipantMediaPermissions {
  canPublishMicrophone: boolean;
  canPublishCamera: boolean;
}

export interface MeetingNotification {
  id: string;
  meetingId: string;
  meetingTitle: string;
  message: string;
  type: MeetingNotificationType;
  read: boolean;
  createdAt: string;
}
