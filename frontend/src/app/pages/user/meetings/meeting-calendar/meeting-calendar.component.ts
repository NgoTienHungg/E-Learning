import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { Subscription } from 'rxjs';
import { AuthService } from '../../../../core/auth.service';
import { CourseService } from '../../../../core/course.service';
import { Course } from '../../../../core/course.models';
import { MeetingService } from '../../../../core/meeting.service';
import { Meeting } from '../../../../core/meeting.models';

interface CalendarDay {
  date: Date;
  day: number;
  inMonth: boolean;
  isToday: boolean;
}

@Component({
  selector: 'app-meeting-calendar',
  standalone: true,
  imports: [FormsModule],
  templateUrl: './meeting-calendar.component.html',
  styleUrl: './meeting-calendar.component.css'
})
export class MeetingCalendarComponent implements OnInit, OnDestroy {
  private readonly meetingsApi = inject(MeetingService);
  private readonly coursesApi = inject(CourseService);
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private routeSubscription?: Subscription;

  readonly teacher = this.auth.getRole() === 'TEACHER';
  meetings: Meeting[] = [];
  courses: Course[] = [];
  loading = true;
  error = '';
  success = '';
  createError = '';
  creating = false;
  modalOpen = false;
  highlightMeetingId = '';
  calendarMode: 'month' | 'week' = 'month';
  selectedDate = this.startOfDay(new Date());
  calendarDate = new Date();
  readonly weekdays = ['T2', 'T3', 'T4', 'T5', 'T6', 'T7', 'CN'];
  form = { courseId: '', title: '', startTime: '', endTime: '' };

  ngOnInit(): void {
    this.routeSubscription = this.route.queryParamMap.subscribe(params => {
      this.highlightMeetingId = params.get('meeting') ?? '';
      this.selectMeetingDay(this.highlightMeetingId);
    });
    this.loadMeetings();
    if (this.teacher) this.loadTeacherCourses();
  }

  ngOnDestroy(): void {
    this.routeSubscription?.unsubscribe();
  }

  get calendarDays(): CalendarDay[] {
    const today = this.startOfDay(new Date());
    if (this.calendarMode === 'week') {
      const start = this.startOfWeek(this.selectedDate);
      return Array.from({ length: 7 }, (_, index) => this.toCalendarDay(this.addDays(start, index), today));
    }

    const monthStart = new Date(this.calendarDate.getFullYear(), this.calendarDate.getMonth(), 1);
    const gridStart = this.startOfWeek(monthStart);
    return Array.from({ length: 42 }, (_, index) => {
      const date = this.addDays(gridStart, index);
      return { ...this.toCalendarDay(date, today), inMonth: date.getMonth() === this.calendarDate.getMonth() };
    });
  }

  get selectedDayMeetings(): Meeting[] {
    return this.meetings.filter(meeting =>
      this.startOfDay(new Date(meeting.startTime)).getTime() === this.selectedDate.getTime());
  }

  get monthLabel(): string {
    return new Intl.DateTimeFormat('vi-VN', { month: 'long', year: 'numeric' }).format(this.calendarDate);
  }

  get selectedDateLabel(): string {
    return new Intl.DateTimeFormat('vi-VN', {
      weekday: 'long', day: '2-digit', month: '2-digit', year: 'numeric'
    }).format(this.selectedDate);
  }

  get minStartTime(): string {
    const min = new Date();
    if (min.getSeconds() > 0 || min.getMilliseconds() > 0) {
      min.setMinutes(min.getMinutes() + 1);
    }
    min.setSeconds(0, 0);
    return this.toDateTimeLocal(min);
  }

  loadMeetings(): void {
    this.loading = true;
    this.error = '';
    this.meetingsApi.getMeetings().subscribe({
      next: meetings => {
        this.meetings = [...meetings].sort((a, b) =>
          new Date(a.startTime).getTime() - new Date(b.startTime).getTime());
        this.selectMeetingDay(this.highlightMeetingId);
        this.loading = false;
      },
      error: () => {
        this.error = 'Không thể tải lịch học. Vui lòng thử lại.';
        this.loading = false;
      }
    });
  }

  openCreateModal(): void {
    this.createError = '';
    this.success = '';
    this.form = { courseId: '', title: '', startTime: '', endTime: '' };
    this.modalOpen = true;
  }

  closeCreateModal(): void {
    if (!this.creating) this.modalOpen = false;
  }

  createMeeting(): void {
    if (this.creating) return;

    if (!this.form.courseId || !this.form.title.trim() ||
        !this.form.startTime || !this.form.endTime) {
      this.createError = 'Vui lòng điền đầy đủ khóa học, tiêu đề, thời gian bắt đầu và thời gian kết thúc.';
      return;
    }

    const startTime = new Date(this.form.startTime).getTime();
    const endTime = new Date(this.form.endTime).getTime();
    if (!Number.isFinite(startTime) || !Number.isFinite(endTime)) {
      this.createError = 'Thời gian không hợp lệ. Vui lòng kiểm tra lại ngày và giờ.';
      return;
    }
    if (startTime < Date.now()) {
      this.createError = 'Thời gian bắt đầu không được ở quá khứ. Vui lòng chọn thời điểm hiện tại hoặc tương lai.';
      return;
    }
    if (endTime <= startTime) {
      this.createError = 'Thời gian kết thúc phải sau thời gian bắt đầu.';
      return;
    }

    this.creating = true;
    this.createError = '';
    this.meetingsApi.createMeeting({
      courseId: this.form.courseId,
      title: this.form.title.trim(),
      startTime: `${this.form.startTime}:00`,
      endTime: `${this.form.endTime}:00`
    }).subscribe({
      next: meeting => {
        this.meetings = [...this.meetings, meeting]
          .sort((a, b) => new Date(a.startTime).getTime() - new Date(b.startTime).getTime());
        this.selectedDate = this.startOfDay(new Date(meeting.startTime));
        this.calendarDate = new Date(meeting.startTime);
        this.creating = false;
        this.modalOpen = false;
        this.success = 'Đã tạo lịch học và gửi thông báo cho học viên.';
      },
      error: error => {
        this.createError = this.errorMessage(error, 'Không thể tạo lịch học. Vui lòng thử lại.');
        this.creating = false;
      }
    });
  }

  changePeriod(amount: number): void {
    if (this.calendarMode === 'week') {
      this.selectedDate = this.addDays(this.selectedDate, amount * 7);
      this.calendarDate = new Date(this.selectedDate);
    }
    else this.calendarDate = new Date(this.calendarDate.getFullYear(), this.calendarDate.getMonth() + amount, 1);
  }

  goToToday(): void {
    this.selectedDate = this.startOfDay(new Date());
    this.calendarDate = new Date(this.selectedDate);
  }

  selectDay(day: CalendarDay): void {
    this.selectedDate = this.startOfDay(day.date);
    this.calendarDate = new Date(day.date);
    if (this.calendarMode === 'month' && !day.inMonth) {
      this.calendarDate = new Date(day.date.getFullYear(), day.date.getMonth(), 1);
    }
  }

  statusFor(meeting: Meeting): 'upcoming' | 'live' | 'ended' | 'cancelled' {
    if (meeting.status === 'CANCELLED') return 'cancelled';
    const now = Date.now();
    const start = new Date(meeting.startTime).getTime();
    const end = new Date(meeting.endTime).getTime();
    if (now < start) return 'upcoming';
    return now < end ? 'live' : 'ended';
  }

  statusLabel(meeting: Meeting): string {
    switch (this.statusFor(meeting)) {
      case 'live': return 'Đang diễn ra';
      case 'ended': return 'Đã kết thúc';
      case 'cancelled': return 'Đã hủy';
      default: return 'Sắp diễn ra';
    }
  }

  hasMeetingOn(day: CalendarDay): boolean {
    const timestamp = this.startOfDay(day.date).getTime();
    return this.meetings.some(meeting => this.startOfDay(new Date(meeting.startTime)).getTime() === timestamp);
  }

  canJoin(meeting: Meeting): boolean {
    return this.statusFor(meeting) === 'live';
  }

  joinMeeting(meeting: Meeting): void {
    void this.router.navigate(['/meetings/room', meeting.id]);
  }

  formatDate(date: string): string {
    return new Intl.DateTimeFormat('vi-VN', {
      weekday: 'long', day: '2-digit', month: '2-digit', year: 'numeric'
    }).format(new Date(date));
  }

  formatTime(date: string): string {
    return new Intl.DateTimeFormat('vi-VN', { hour: '2-digit', minute: '2-digit' }).format(new Date(date));
  }

  private loadTeacherCourses(): void {
    this.coursesApi.getTeacherCourses().subscribe({
      next: result => this.courses = result.courses,
      error: () => this.error = 'Không thể tải danh sách khóa học của giảng viên.'
    });
  }

  private selectMeetingDay(meetingId: string): void {
    const meeting = this.meetings.find(item => item.id === meetingId);
    if (!meeting) return;
    this.selectedDate = this.startOfDay(new Date(meeting.startTime));
    this.calendarDate = new Date(meeting.startTime);
    setTimeout(() => document.getElementById(`meeting-${meetingId}`)
      ?.scrollIntoView({ behavior: 'smooth', block: 'center' }), 0);
  }

  private errorMessage(error: unknown, fallback: string): string {
    if (error instanceof HttpErrorResponse) {
      const message = error.error?.message ?? error.error?.detail;
      if (typeof message === 'string') return message;
      if (error.status === 409) return 'Lịch giảng dạy bị trùng khung giờ. Hãy chọn thời gian khác.';
    }
    return fallback;
  }

  private toCalendarDay(date: Date, today: Date): CalendarDay {
    return {
      date,
      day: date.getDate(),
      inMonth: date.getMonth() === this.calendarDate.getMonth(),
      isToday: date.getTime() === today.getTime()
    };
  }

  private startOfWeek(date: Date): Date {
    const result = this.startOfDay(date);
    result.setDate(result.getDate() - ((result.getDay() + 6) % 7));
    return result;
  }

  private startOfDay(date: Date): Date {
    return new Date(date.getFullYear(), date.getMonth(), date.getDate());
  }

  private addDays(date: Date, amount: number): Date {
    const result = new Date(date);
    result.setDate(result.getDate() + amount);
    return result;
  }

  private toDateTimeLocal(date: Date): string {
    const year = date.getFullYear();
    const month = String(date.getMonth() + 1).padStart(2, '0');
    const day = String(date.getDate()).padStart(2, '0');
    const hours = String(date.getHours()).padStart(2, '0');
    const minutes = String(date.getMinutes()).padStart(2, '0');
    return `${year}-${month}-${day}T${hours}:${minutes}`;
  }
}
