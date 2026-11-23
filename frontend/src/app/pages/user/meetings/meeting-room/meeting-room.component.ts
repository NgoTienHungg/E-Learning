import {
  AfterViewChecked,
  Component,
  ElementRef,
  HostListener,
  NgZone,
  OnDestroy,
  OnInit,
  QueryList,
  ViewChild,
  ViewChildren,
  inject
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { TrackSource } from '@livekit/protocol';
import { Participant, Room, RoomEvent, Track } from 'livekit-client';
import { firstValueFrom } from 'rxjs';
import {
  JoinMeetingResponse,
  Meeting,
  ParticipantMediaPermissions
} from '../../../../core/meeting.models';
import { MeetingService } from '../../../../core/meeting.service';

type MediaDevice = 'microphone' | 'camera';

type MediaControlMessage =
  | { type: 'media-request'; requestId: string; device: MediaDevice }
  | { type: 'media-decision'; requestId: string; device: MediaDevice; approved: boolean }
  | { type: 'media-forced-off'; device: MediaDevice };

interface ParticipantTile {
  identity: string;
  name: string;
  initials: string;
  isLocal: boolean;
  hasVideo: boolean;
  isMicrophoneEnabled: boolean;
  isCameraEnabled: boolean;
  canPublishMicrophone: boolean;
  canPublishCamera: boolean;
}

interface MediaPermissionRequest {
  requestId: string;
  identity: string;
  name: string;
  device: MediaDevice;
}

interface ChatMessage {
  id: number;
  sender: string;
  senderInitial: string;
  text: string;
  time: string;
  isLocal: boolean;
}

@Component({
  selector: 'app-meeting-room',
  standalone: true,
  imports: [FormsModule, RouterLink],
  templateUrl: './meeting-room.component.html',
  styleUrl: './meeting-room.component.css'
})
export class MeetingRoomComponent implements AfterViewChecked, OnInit, OnDestroy {
  private readonly meetingsApi = inject(MeetingService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly ngZone = inject(NgZone);
  private readonly attachedMedia = new Map<Track, HTMLMediaElement>();
  private readonly chatTopic = 'meeting-chat';
  private readonly mediaControlTopic = 'meeting-media-control';
  private readonly encoder = new TextEncoder();
  private readonly decoder = new TextDecoder();
  private readonly participantsPerPage = 6;
  private readonly pendingLocalMediaRequests = new Map<MediaDevice, string>();
  private readonly approvedLocalMediaDevices = new Set<MediaDevice>();
  private readonly approvedDevicesAwaitingPermission = new Set<MediaDevice>();
  private readonly mediaPermissionWaitTimeouts = new Map<MediaDevice, ReturnType<typeof setTimeout>>();
  private readonly mediaPermissionPollIntervals = new Map<MediaDevice, ReturnType<typeof setInterval>>();
  private readonly participantMediaPermissions = new Map<string, ParticipantMediaPermissions>();
  private readonly updatingParticipantPermissions = new Set<string>();
  private room?: Room;
  private leaving = false;
  private messageSequence = 0;
  private requestSequence = 0;
  private shouldScrollChat = false;
  private mediaNoticeTimer?: ReturnType<typeof setTimeout>;
  private leaveConfirmationPromise?: Promise<boolean>;
  private leaveConfirmationResolver?: (leave: boolean) => void;

  @ViewChildren('mediaHost') private mediaHosts!: QueryList<ElementRef<HTMLDivElement>>;
  @ViewChild('chatLog') private chatLog?: ElementRef<HTMLDivElement>;
  @ViewChild('roomShell') private roomShell?: ElementRef<HTMLElement>;

  meeting?: Meeting;
  meetingId = '';
  loading = true;
  connected = false;
  connecting = false;
  error = '';
  microphoneEnabled = false;
  cameraEnabled = false;
  screenShareEnabled = false;
  chatOpen = false;
  chatDraft = '';
  participants: ParticipantTile[] = [];
  participantPage = 0;
  chatMessages: ChatMessage[] = [];
  mediaRequests: MediaPermissionRequest[] = [];
  mediaRequestPanelOpen = false;
  mediaNotice = '';
  leaveConfirmationOpen = false;

  get isTeacher(): boolean {
    return Boolean(
      this.meeting
      && this.room
      && this.meeting.teacherId === this.room.localParticipant.identity
    );
  }

  get microphoneRequests(): MediaPermissionRequest[] {
    return this.mediaRequests.filter(request => request.device === 'microphone');
  }

  get cameraRequests(): MediaPermissionRequest[] {
    return this.mediaRequests.filter(request => request.device === 'camera');
  }

  isMediaRequestPending(device: MediaDevice): boolean {
    return this.pendingLocalMediaRequests.has(device)
      || this.approvedDevicesAwaitingPermission.has(device);
  }

  isUpdatingParticipantPermissions(identity: string): boolean {
    return this.updatingParticipantPermissions.has(identity);
  }

  get visibleParticipants(): ParticipantTile[] {
    const start = this.participantPage * this.participantsPerPage;
    return this.participants.slice(start, start + this.participantsPerPage);
  }

  get participantPageCount(): number {
    return Math.ceil(this.participants.length / this.participantsPerPage);
  }

  previousParticipantPage(): void {
    this.participantPage = Math.max(0, this.participantPage - 1);
  }

  nextParticipantPage(): void {
    this.participantPage = Math.min(
      Math.max(0, this.participantPageCount - 1),
      this.participantPage + 1
    );
  }

  async toggleParticipantFullscreen(identity: string): Promise<void> {
    const host = this.mediaHosts?.toArray()
      .find(item => item.nativeElement.dataset['identity'] === identity)?.nativeElement;
    const tile = host?.closest<HTMLElement>('.participant-tile');
    if (!tile) {
      return;
    }

    try {
      if (document.fullscreenElement === tile) {
        await document.exitFullscreen();
      } else {
        await tile.requestFullscreen();
      }
    } catch (error) {
      console.error('Could not toggle participant fullscreen mode', error);
      this.error = 'Không thể bật chế độ toàn màn hình cho người tham gia này.';
    }
  }

  ngOnInit(): void {
    this.meetingId = this.route.snapshot.paramMap.get('meetingId') ?? '';
    if (!this.meetingId) {
      this.error = 'Không tìm thấy mã cuộc họp.';
      this.loading = false;
      return;
    }

    this.meetingsApi.getMeeting(this.meetingId).subscribe({
      next: meeting => {
        this.meeting = meeting;
        this.connectToRoom();
      },
      error: () => {
        this.error = 'Không thể tải thông tin cuộc họp.';
        this.loading = false;
      }
    });
  }

  ngAfterViewChecked(): void {
    this.syncMediaElements();
    if (this.shouldScrollChat) {
      this.scrollChatToBottom();
      this.shouldScrollChat = false;
    }
  }

  ngOnDestroy(): void {
    if (this.mediaNoticeTimer) {
      clearTimeout(this.mediaNoticeTimer);
    }
    for (const timeout of this.mediaPermissionWaitTimeouts.values()) {
      clearTimeout(timeout);
    }
    for (const interval of this.mediaPermissionPollIntervals.values()) {
      clearInterval(interval);
    }
    this.disconnectRoom();
  }

  confirmNavigationAway(): Promise<boolean> {
    if (this.leaving || (!this.room && !this.connecting && !this.connected)) {
      return Promise.resolve(true);
    }
    if (this.leaveConfirmationPromise) {
      return this.leaveConfirmationPromise;
    }

    this.leaveConfirmationOpen = true;
    this.leaveConfirmationPromise = new Promise(resolve => {
      this.leaveConfirmationResolver = resolve;
    });
    return this.leaveConfirmationPromise;
  }

  resolveLeaveConfirmation(leave: boolean): void {
    const resolve = this.leaveConfirmationResolver;
    this.leaveConfirmationResolver = undefined;
    this.leaveConfirmationPromise = undefined;
    this.leaveConfirmationOpen = false;
    if (leave) {
      this.leaving = true;
    }
    resolve?.(leave);
  }

  @HostListener('window:beforeunload', ['$event'])
  confirmTabClose(event: BeforeUnloadEvent): void {
    if (!this.room || this.leaving) {
      return;
    }
    event.preventDefault();
    event.returnValue = '';
  }

  leaveMeeting(): void {
    void this.router.navigate(['/meetings']);
  }

  async toggleMicrophone(): Promise<void> {
    if (!this.room) {
      return;
    }
    if (!this.isTeacher && !this.approvedLocalMediaDevices.has('microphone')) {
      await this.requestMediaPermission('microphone');
      return;
    }
    try {
      await this.room.localParticipant.setMicrophoneEnabled(!this.microphoneEnabled);
      this.updateParticipants();
    } catch (error) {
      console.error('Could not change LiveKit microphone state', error);
      this.error = 'Không thể bật hoặc tắt micro. Kiểm tra quyền truy cập thiết bị.';
    }
  }

  async toggleCamera(): Promise<void> {
    if (!this.room) {
      return;
    }
    if (!this.isTeacher && !this.approvedLocalMediaDevices.has('camera')) {
      await this.requestMediaPermission('camera');
      return;
    }
    try {
      await this.room.localParticipant.setCameraEnabled(!this.cameraEnabled);
      this.updateParticipants();
    } catch (error) {
      console.error('Could not change LiveKit camera state', error);
      this.error = 'Không thể bật hoặc tắt camera. Kiểm tra quyền truy cập thiết bị.';
    }
  }

  async toggleScreenShare(): Promise<void> {
    if (!this.room) {
      return;
    }
    try {
      await this.room.localParticipant.setScreenShareEnabled(!this.screenShareEnabled);
      this.updateParticipants();
    } catch (error) {
      console.error('Could not change LiveKit screen share state', error);
      this.error = 'Không thể chia sẻ màn hình. Kiểm tra quyền chia sẻ của trình duyệt.';
    }
  }

  async acceptMediaRequest(request: MediaPermissionRequest): Promise<void> {
    const participant = this.room?.remoteParticipants.get(request.identity);
    if (!this.isTeacher || !participant || this.isUpdatingParticipantPermissions(request.identity)) {
      return;
    }

    this.updatingParticipantPermissions.add(request.identity);
    const permissions = { ...this.currentParticipantMediaPermissions(participant) };
    if (request.device === 'microphone') {
      permissions.canPublishMicrophone = true;
    } else {
      permissions.canPublishCamera = true;
    }

    try {
      await firstValueFrom(this.meetingsApi.updateParticipantMediaPermissions(
        this.meetingId,
        request.identity,
        permissions
      ));
      this.participantMediaPermissions.set(request.identity, permissions);
      await this.sendMediaControl({
        type: 'media-decision',
        requestId: request.requestId,
        device: request.device,
        approved: true
      }, request.identity);
      this.removeMediaRequest(request.requestId);
      this.showMediaNotice(`Đã chấp nhận yêu cầu ${this.mediaDeviceName(request.device)} của ${request.name}.`);
    } catch (error) {
      console.error('Could not approve participant media request', error);
      this.error = 'Không thể cấp quyền media cho học viên. Hãy thử lại.';
    } finally {
      this.updatingParticipantPermissions.delete(request.identity);
    }
  }

  async rejectMediaRequest(request: MediaPermissionRequest): Promise<void> {
    try {
      await this.sendMediaControl({
        type: 'media-decision',
        requestId: request.requestId,
        device: request.device,
        approved: false
      }, request.identity);
      this.removeMediaRequest(request.requestId);
    } catch (error) {
      console.error('Could not reject participant media request', error);
      this.error = 'Không thể gửi phản hồi từ chối. Hãy thử lại.';
    }
  }

  async forceDisableParticipantMedia(identity: string, device: MediaDevice): Promise<void> {
    const participant = this.room?.remoteParticipants.get(identity);
    if (!this.isTeacher || !participant || this.isUpdatingParticipantPermissions(identity)) {
      return;
    }

    this.updatingParticipantPermissions.add(identity);
    const permissions = { ...this.currentParticipantMediaPermissions(participant) };
    if (device === 'microphone') {
      permissions.canPublishMicrophone = false;
    } else {
      permissions.canPublishCamera = false;
    }

    try {
      await firstValueFrom(this.meetingsApi.updateParticipantMediaPermissions(
        this.meetingId,
        identity,
        permissions
      ));
      this.participantMediaPermissions.set(identity, permissions);
      await this.sendMediaControl({ type: 'media-forced-off', device }, identity);
      this.showMediaNotice(`Đã tắt ${this.mediaDeviceName(device)} của ${participant.name || 'học viên'}.`);
    } catch (error) {
      console.error('Could not force participant media off', error);
      this.error = `Không thể tắt ${this.mediaDeviceName(device)} của học viên. Hãy thử lại.`;
    } finally {
      this.updatingParticipantPermissions.delete(identity);
    }
  }

  toggleChatPanel(): void {
    this.chatOpen = !this.chatOpen;
    if (this.chatOpen) {
      this.mediaRequestPanelOpen = false;
    }
    this.shouldScrollChat = this.chatOpen;
  }

  toggleMediaRequestPanel(): void {
    this.mediaRequestPanelOpen = !this.mediaRequestPanelOpen;
    if (this.mediaRequestPanelOpen) {
      this.chatOpen = false;
    }
  }

  async toggleFullscreen(): Promise<void> {
    try {
      if (document.fullscreenElement) {
        await document.exitFullscreen();
      } else {
        await this.roomShell?.nativeElement.requestFullscreen();
      }
    } catch (error) {
      console.error('Could not toggle meeting fullscreen mode', error);
      this.error = 'Không thể bật chế độ toàn màn hình trên trình duyệt này.';
    }
  }

  async sendChatMessage(): Promise<void> {
    const text = this.chatDraft.trim();
    if (!text || !this.room) {
      return;
    }
    try {
      await this.room.localParticipant.publishData(this.encoder.encode(text), {
        reliable: true,
        topic: this.chatTopic
      });
      this.appendChatMessage(
        this.room.localParticipant.name,
        text,
        true
      );
      this.chatDraft = '';
      this.error = '';
    } catch (error) {
      console.error('Could not send LiveKit chat message', error);
      this.error = 'Không thể gửi tin nhắn trong phòng học.';
    }
  }

  private async requestMediaPermission(device: MediaDevice): Promise<void> {
    if (!this.room || !this.meeting?.teacherId || this.isMediaRequestPending(device)) {
      return;
    }

    const requestId = `${device}-${Date.now()}-${++this.requestSequence}`;
    this.pendingLocalMediaRequests.set(device, requestId);
    try {
      await this.sendMediaControl({
        type: 'media-request',
        requestId,
        device
      }, this.meeting.teacherId);
      this.showMediaNotice(`Đã gửi yêu cầu bật ${this.mediaDeviceName(device)} tới giảng viên.`);
    } catch (error) {
      this.pendingLocalMediaRequests.delete(device);
      console.error('Could not send media permission request', error);
      this.error = `Không thể gửi yêu cầu bật ${this.mediaDeviceName(device)}. Hãy thử lại.`;
    }
  }

  private async sendMediaControl(
    message: MediaControlMessage,
    destinationIdentity: string
  ): Promise<void> {
    if (!this.room) {
      throw new Error('Meeting room is not connected');
    }
    await this.room.localParticipant.publishData(
      this.encoder.encode(JSON.stringify(message)),
      {
        reliable: true,
        topic: this.mediaControlTopic,
        destinationIdentities: [destinationIdentity]
      }
    );
  }

  private handleMediaControl(payload: Uint8Array, sender: Participant): void {
    let value: unknown;
    try {
      value = JSON.parse(this.decoder.decode(payload));
    } catch (error) {
      console.warn('Received malformed meeting media control data', error);
      return;
    }
    if (!this.isMediaControlMessage(value)) {
      return;
    }

    if (this.isTeacher && value.type === 'media-request') {
      if (sender.identity === this.meeting?.teacherId) {
        return;
      }
      const alreadyPending = this.mediaRequests.some(request =>
        request.identity === sender.identity && request.device === value.device);
      if (!alreadyPending) {
        this.mediaRequests = [...this.mediaRequests, {
          requestId: value.requestId,
          identity: sender.identity,
          name: this.displayName(sender.name, false),
          device: value.device
        }];
        this.showMediaNotice(`${this.displayName(sender.name, false)} yêu cầu bật ${this.mediaDeviceName(value.device)}.`);
      }
      return;
    }

    if (!this.isTeacher && sender.identity === this.meeting?.teacherId) {
      void this.handleTeacherMediaControl(value);
    }
  }

  private isMediaControlMessage(value: unknown): value is MediaControlMessage {
    if (typeof value !== 'object' || value === null || !('type' in value)) {
      return false;
    }
    const message = value as Record<string, unknown>;
    if (message['device'] !== 'microphone' && message['device'] !== 'camera') {
      return false;
    }
    if (message['type'] === 'media-forced-off') {
      return true;
    }
    if (typeof message['requestId'] !== 'string') {
      return false;
    }
    if (message['type'] === 'media-request') {
      return true;
    }
    return message['type'] === 'media-decision' && typeof message['approved'] === 'boolean';
  }

  private async handleTeacherMediaControl(message: MediaControlMessage): Promise<void> {
    if (message.type === 'media-decision') {
      if (this.pendingLocalMediaRequests.get(message.device) !== message.requestId) {
        return;
      }
      this.pendingLocalMediaRequests.delete(message.device);
      if (!message.approved) {
        this.showMediaNotice(`Giảng viên đã từ chối yêu cầu bật ${this.mediaDeviceName(message.device)}.`);
        return;
      }

      this.approvedLocalMediaDevices.add(message.device);
      if (this.room && this.readParticipantMediaPermissions(this.room.localParticipant)[
        message.device === 'microphone' ? 'canPublishMicrophone' : 'canPublishCamera'
      ]) {
        try {
          await this.setLocalMediaEnabled(message.device, true);
          this.showMediaNotice(`Giảng viên đã chấp nhận. ${this.mediaDeviceName(message.device)} đã được bật.`);
        } catch (error) {
          console.error('Could not enable approved local media', error);
          this.error = this.approvedMediaDeviceError(message.device, error);
        }
      } else {
        this.waitForMediaPermission(message.device);
      }
      return;
    }

    if (message.type === 'media-forced-off') {
      this.approvedLocalMediaDevices.delete(message.device);
      this.approvedDevicesAwaitingPermission.delete(message.device);
      this.clearMediaPermissionWaitTimeout(message.device);
      this.clearMediaPermissionPollInterval(message.device);
      try {
        await this.setLocalMediaEnabled(message.device, false);
        this.showMediaNotice(`Giảng viên đã tắt ${this.mediaDeviceName(message.device)}. Gửi yêu cầu mới nếu cần bật lại.`);
      } catch (error) {
        console.error('Could not disable media after teacher request', error);
        this.error = `Giảng viên đã tắt quyền ${this.mediaDeviceName(message.device)} nhưng thiết bị chưa dừng được.`;
      }
    }
  }

  private async setLocalMediaEnabled(device: MediaDevice, enabled: boolean): Promise<void> {
    if (!this.room) {
      throw new Error('Meeting room is not connected');
    }
    let lastError: unknown;
    for (let attempt = 0; attempt < (enabled ? 3 : 1); attempt++) {
      try {
        if (device === 'microphone') {
          await this.room.localParticipant.setMicrophoneEnabled(enabled);
        } else {
          await this.room.localParticipant.setCameraEnabled(enabled);
        }
        this.updateParticipants();
        return;
      } catch (error) {
        lastError = error;
        if (enabled && attempt < 2) {
          await new Promise(resolve => setTimeout(resolve, 300 * (attempt + 1)));
        }
      }
    }
    throw lastError;
  }

  private async enableApprovedMediaWhenPermissionArrives(): Promise<void> {
    for (const device of this.approvedDevicesAwaitingPermission) {
      if (!this.room || !this.readParticipantMediaPermissions(this.room.localParticipant)[
        device === 'microphone' ? 'canPublishMicrophone' : 'canPublishCamera'
      ]) {
        continue;
      }

      this.approvedDevicesAwaitingPermission.delete(device);
      this.clearMediaPermissionWaitTimeout(device);
      this.clearMediaPermissionPollInterval(device);
      try {
        await this.setLocalMediaEnabled(device, true);
        this.showMediaNotice(`Giảng viên đã chấp nhận. ${this.mediaDeviceName(device)} đã được bật.`);
      } catch (error) {
        console.error('Could not enable approved local media', error);
        this.error = this.approvedMediaDeviceError(device, error);
      }
    }
  }

  private approvedMediaDeviceError(device: MediaDevice, error: unknown): string {
    const name = error instanceof DOMException ? error.name : '';
    if (name === 'NotAllowedError' || name === 'SecurityError') {
      return `Đã được duyệt nhưng trình duyệt đang chặn ${this.mediaDeviceName(device)}. Hãy cho phép camera/micro trên biểu tượng khóa của trình duyệt rồi thử lại.`;
    }
    if (name === 'NotFoundError' || name === 'DevicesNotFoundError') {
      return `Đã được duyệt nhưng không tìm thấy ${this.mediaDeviceName(device)} trên thiết bị này.`;
    }
    if (name === 'NotReadableError' || name === 'TrackStartError') {
      return `Đã được duyệt nhưng ${this.mediaDeviceName(device)} đang được ứng dụng khác sử dụng. Hãy đóng ứng dụng khác rồi thử lại.`;
    }
    return `Đã được duyệt nhưng không thể bật ${this.mediaDeviceName(device)}. Hãy kiểm tra quyền truy cập thiết bị.`;
  }

  private waitForMediaPermission(device: MediaDevice): void {
    this.approvedDevicesAwaitingPermission.add(device);
    this.clearMediaPermissionWaitTimeout(device);
    this.clearMediaPermissionPollInterval(device);
    const interval = setInterval(() => {
      if (!this.room) {
        return;
      }
      void this.enableApprovedMediaWhenPermissionArrives();
    }, 500);
    this.mediaPermissionPollIntervals.set(device, interval);
    this.mediaPermissionWaitTimeouts.set(device, setTimeout(() => {
      this.approvedDevicesAwaitingPermission.delete(device);
      this.mediaPermissionWaitTimeouts.delete(device);
      this.clearMediaPermissionPollInterval(device);
      this.error = `Giảng viên đã duyệt nhưng quyền bật ${this.mediaDeviceName(device)} chưa được cập nhật. Hãy thử lại.`;
    }, 10000));
    this.showMediaNotice(`Đã được duyệt, đang chờ quyền bật ${this.mediaDeviceName(device)}.`);
  }

  private clearMediaPermissionWaitTimeout(device: MediaDevice): void {
    const timeout = this.mediaPermissionWaitTimeouts.get(device);
    if (timeout) {
      clearTimeout(timeout);
      this.mediaPermissionWaitTimeouts.delete(device);
    }
  }

  private clearMediaPermissionPollInterval(device: MediaDevice): void {
    const interval = this.mediaPermissionPollIntervals.get(device);
    if (interval) {
      clearInterval(interval);
      this.mediaPermissionPollIntervals.delete(device);
    }
  }

  private readParticipantMediaPermissions(participant: Participant): ParticipantMediaPermissions {
    const permission = participant.permissions;
    const sources = permission?.canPublishSources ?? [];
    const canPublishSource = (source: TrackSource): boolean =>
      Boolean(permission?.canPublish && (sources.length === 0 || sources.includes(source)));
    return {
      canPublishMicrophone: canPublishSource(TrackSource.MICROPHONE),
      canPublishCamera: canPublishSource(TrackSource.CAMERA)
    };
  }

  private currentParticipantMediaPermissions(participant: Participant): ParticipantMediaPermissions {
    return this.participantMediaPermissions.get(participant.identity)
      ?? this.readParticipantMediaPermissions(participant);
  }

  private removeMediaRequest(requestId: string): void {
    this.mediaRequests = this.mediaRequests.filter(request => request.requestId !== requestId);
  }

  private showMediaNotice(message: string): void {
    this.mediaNotice = message;
    if (this.mediaNoticeTimer) {
      clearTimeout(this.mediaNoticeTimer);
    }
    this.mediaNoticeTimer = setTimeout(() => {
      this.mediaNotice = '';
      this.mediaNoticeTimer = undefined;
    }, 5000);
  }

  private mediaDeviceName(device: MediaDevice): string {
    return device === 'microphone' ? 'micro' : 'camera';
  }

  private connectToRoom(): void {
    this.connecting = true;
    this.meetingsApi.getJoinToken(this.meetingId).subscribe({
      next: credentials => void this.connectToLiveKit(credentials),
      error: () => {
        this.error = 'Không thể cấp quyền tham gia. Hãy kiểm tra đăng ký khóa học và thử lại.';
        this.loading = false;
        this.connecting = false;
      }
    });
  }

  private async connectToLiveKit(credentials: JoinMeetingResponse): Promise<void> {
    if (!credentials?.serverUrl?.trim() || !credentials?.token?.trim()) {
      this.error = 'Backend chưa trả LiveKit URL/token hợp lệ. Hãy khởi động lại meeting-service và kiểm tra cấu hình LIVEKIT_URL.';
      this.loading = false;
      this.connecting = false;
      return;
    }

    let serverUrl: URL;
    try {
      serverUrl = new URL(credentials.serverUrl);
    } catch {
      this.error = 'LiveKit URL không hợp lệ. Hãy kiểm tra cấu hình LIVEKIT_URL.';
      this.loading = false;
      this.connecting = false;
      return;
    }
    if (serverUrl.protocol !== 'wss:' && serverUrl.protocol !== 'ws:') {
      this.error = 'LiveKit URL phải dùng giao thức ws:// hoặc wss://.';
      this.loading = false;
      this.connecting = false;
      return;
    }

    const room = new Room({ adaptiveStream: true, dynacast: true });
    this.room = room;
    this.registerRoomEvents(room);

    try {
      await room.connect(credentials.serverUrl, credentials.token);
      this.ngZone.run(() => {
        this.connected = true;
        this.connecting = false;
        this.loading = false;
        this.error = '';
        this.updateParticipants();
      });
      await this.enableLocalMedia(room);
    } catch (error) {
      console.error('LiveKit connection failed', error);
      this.disconnectRoom();
      this.ngZone.run(() => {
        this.error = 'Không thể kết nối LiveKit. Kiểm tra server URL, API key/secret và cổng WebRTC.';
        this.connected = false;
        this.connecting = false;
        this.loading = false;
      });
    }
  }

  private registerRoomEvents(room: Room): void {
    room
      .on(RoomEvent.ParticipantConnected, participant => this.runInAngular(() => {
        if (this.isTeacher) {
          this.participantMediaPermissions.set(
            participant.identity,
            this.readParticipantMediaPermissions(participant)
          );
        }
        this.updateParticipants();
      }))
      .on(RoomEvent.ParticipantDisconnected, participant => this.runInAngular(() => {
        this.participantMediaPermissions.delete(participant.identity);
        this.mediaRequests = this.mediaRequests.filter(request => request.identity !== participant.identity);
        this.updateParticipants();
      }))
      .on(RoomEvent.TrackSubscribed, (_track, _publication, participant) =>
        this.runInAngular(() => this.updateParticipant(participant)))
      .on(RoomEvent.TrackUnsubscribed, (_track, _publication, participant) =>
        this.runInAngular(() => this.updateParticipant(participant)))
      .on(RoomEvent.LocalTrackPublished, () => this.runInAngular(() => this.updateParticipants()))
      .on(RoomEvent.LocalTrackUnpublished, () => this.runInAngular(() => this.updateParticipants()))
      .on(RoomEvent.TrackMuted, (_publication, participant) =>
        this.runInAngular(() => this.updateParticipant(participant)))
      .on(RoomEvent.TrackUnmuted, (_publication, participant) =>
        this.runInAngular(() => this.updateParticipant(participant)))
      .on(RoomEvent.ParticipantPermissionsChanged, (_previousPermissions, participant) =>
        this.runInAngular(() => {
          if (participant.isLocal) {
            void this.enableApprovedMediaWhenPermissionArrives();
          } else {
            this.updateParticipant(participant);
          }
        }))
      .on(RoomEvent.DataReceived, (payload, participant, _kind, topic) => {
        if (!participant || participant.identity === room.localParticipant.identity) {
          return;
        }
        if (topic === this.mediaControlTopic) {
          this.runInAngular(() => this.handleMediaControl(payload, participant));
          return;
        }
        if (topic !== this.chatTopic) {
          return;
        }
        const text = this.decoder.decode(payload).trim();
        if (!text) {
          return;
        }
        this.runInAngular(() => {
          this.appendChatMessage(participant?.name, text, false);
        });
      })
      .on(RoomEvent.Disconnected, () => this.runInAngular(() => {
        if (!this.leaving) {
          this.connected = false;
          this.connecting = false;
          this.error = 'Đã mất kết nối với phòng LiveKit.';
        }
        this.updateParticipants();
      }));
  }

  private async enableLocalMedia(room: Room): Promise<void> {
    if (!this.isTeacher) {
      this.ngZone.run(() => this.updateParticipants());
      return;
    }
    try {
      await room.localParticipant.setMicrophoneEnabled(true);
    } catch (error) {
      console.warn('LiveKit microphone is unavailable', error);
      this.ngZone.run(() => {
        this.error = 'Đã vào phòng nhưng chưa bật được micro. Kiểm tra quyền truy cập thiết bị.';
      });
    }
    try {
      await room.localParticipant.setCameraEnabled(true);
    } catch (error) {
      console.warn('LiveKit camera is unavailable', error);
      this.ngZone.run(() => {
        this.error = 'Đã vào phòng nhưng chưa bật được camera. Kiểm tra quyền truy cập thiết bị.';
      });
    }
    this.ngZone.run(() => this.updateParticipants());
  }

  private updateParticipant(participant: Participant): void {
    if (this.isTeacher && !participant.isLocal) {
      this.participantMediaPermissions.set(
        participant.identity,
        this.readParticipantMediaPermissions(participant)
      );
    }
    this.updateParticipants();
  }

  private updateParticipants(): void {
    if (!this.room) {
      this.participants = [];
      this.microphoneEnabled = false;
      this.cameraEnabled = false;
      this.screenShareEnabled = false;
      return;
    }

    const localParticipant = this.room.localParticipant;
    const participants = [localParticipant, ...this.room.remoteParticipants.values()];
    this.participants = participants.map(participant => {
      const name = this.displayName(participant.name, participant.isLocal);
      const cameraPublication = participant.getTrackPublication(Track.Source.Camera);
      const permissions = this.readParticipantMediaPermissions(participant);
      return {
        identity: participant.identity,
        name,
        initials: this.initials(name),
        isLocal: participant.isLocal,
        hasVideo: Boolean(
          participant.getTrackPublication(Track.Source.ScreenShare)?.track
          || cameraPublication?.track
        ),
        isMicrophoneEnabled: participant.isMicrophoneEnabled,
        isCameraEnabled: Boolean(cameraPublication?.track && !cameraPublication.isMuted),
        canPublishMicrophone: permissions.canPublishMicrophone,
        canPublishCamera: permissions.canPublishCamera
      };
    });
    this.participantPage = Math.min(
      this.participantPage,
      Math.max(0, this.participantPageCount - 1)
    );
    this.microphoneEnabled = localParticipant.isMicrophoneEnabled;
    this.cameraEnabled = localParticipant.isCameraEnabled;
    this.screenShareEnabled = localParticipant.isScreenShareEnabled;
  }

  private syncMediaElements(): void {
    if (!this.room || !this.mediaHosts) {
      return;
    }
    const participants = [this.room.localParticipant, ...this.room.remoteParticipants.values()];
    const activeTracks = new Map<Track, { target: HTMLElement; isLocal: boolean }>();

    for (const host of this.mediaHosts.toArray()) {
      const identity = host.nativeElement.dataset['identity'];
      const participant = participants.find(item => item.identity === identity);
      if (!participant) {
        continue;
      }
      const videoTrack = participant.getTrackPublication(Track.Source.ScreenShare)?.track
        ?? participant.getTrackPublication(Track.Source.Camera)?.track;
      const audioTrack = participant.getTrackPublication(Track.Source.Microphone)?.track;
      if (videoTrack) {
        activeTracks.set(videoTrack, { target: host.nativeElement, isLocal: participant.isLocal });
      }
      if (audioTrack) {
        activeTracks.set(audioTrack, { target: host.nativeElement, isLocal: participant.isLocal });
      }
    }

    for (const [track, element] of this.attachedMedia) {
      const active = activeTracks.get(track);
      if (!active || active.target !== element.parentElement) {
        track.detach(element);
        element.remove();
        this.attachedMedia.delete(track);
      }
    }
    for (const [track, active] of activeTracks) {
      if (this.attachedMedia.has(track)) {
        continue;
      }
      const element = track.attach();
      element.autoplay = true;
      element.muted = active.isLocal;
      if (element instanceof HTMLVideoElement) {
        element.playsInline = true;
        element.className = 'participant-video';
        element.style.position = 'absolute';
        element.style.inset = '0';
        element.style.display = 'block';
        element.style.width = '100%';
        element.style.height = '100%';
        element.style.objectFit = 'cover';
      } else {
        element.className = 'participant-audio';
        element.style.display = 'none';
      }
      active.target.appendChild(element);
      this.attachedMedia.set(track, element);
    }
  }

  private appendChatMessage(sender: string | undefined, text: string, isLocal: boolean): void {
    const senderName = this.displayName(sender, isLocal);
    const message: ChatMessage = {
      id: ++this.messageSequence,
      sender: senderName,
      senderInitial: this.initials(senderName),
      text,
      time: new Date().toLocaleTimeString('vi-VN', { hour: '2-digit', minute: '2-digit' }),
      isLocal
    };
    this.chatMessages = [...this.chatMessages, message];
    this.shouldScrollChat = true;
  }

  private displayName(name: string | undefined, isLocal: boolean): string {
    const cleanName = name?.trim();
    if (cleanName && !this.isUuid(cleanName)) {
      return cleanName;
    }
    return isLocal ? 'Bạn' : 'Người tham gia';
  }

  private isUuid(value: string): boolean {
    return /^[\da-f]{8}-[\da-f]{4}-[\da-f]{4}-[\da-f]{4}-[\da-f]{12}$/i.test(value);
  }

  private initials(name: string): string {
    return name
      .split(/\s+/)
      .filter(Boolean)
      .slice(-2)
      .map(part => part.charAt(0))
      .join('')
      .toLocaleUpperCase('vi-VN') || '?';
  }

  private scrollChatToBottom(): void {
    const chatLog = this.chatLog?.nativeElement;
    if (chatLog) {
      chatLog.scrollTop = chatLog.scrollHeight;
    }
  }

  private runInAngular(action: () => void): void {
    this.ngZone.run(action);
  }

  private disconnectRoom(): void {
    const room = this.room;
    this.room = undefined;
    if (room) {
      void room.disconnect();
    }
    for (const [track, element] of this.attachedMedia) {
      track.detach(element);
      element.remove();
    }
    this.attachedMedia.clear();
  }
}
