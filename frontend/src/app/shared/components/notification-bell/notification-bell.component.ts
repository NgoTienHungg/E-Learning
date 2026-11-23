import { Component, HostListener, OnDestroy, OnInit, inject } from '@angular/core';
import { Router } from '@angular/router';
import { Subscription, catchError, interval, of, startWith, switchMap } from 'rxjs';
import { MeetingNotification } from '../../../core/meeting.models';
import { MeetingService } from '../../../core/meeting.service';

@Component({
  selector: 'app-notification-bell',
  standalone: true,
  templateUrl: './notification-bell.component.html',
  styleUrl: './notification-bell.component.css'
})
export class NotificationBellComponent implements OnInit, OnDestroy {
  private readonly meetings = inject(MeetingService);
  private readonly router = inject(Router);
  private pollSubscription?: Subscription;
  notifications: MeetingNotification[] = [];
  unreadCount = 0;
  open = false;
  loading = false;
  error = '';

  ngOnInit(): void {
    this.pollSubscription = interval(60_000).pipe(
      startWith(0),
      switchMap(() => this.meetings.getUnreadCount().pipe(
        catchError(() => {
          this.error = 'Không thể cập nhật số thông báo.';
          return of(this.unreadCount);
        })
      ))
    ).subscribe({
      next: count => this.unreadCount = count
    });
  }

  ngOnDestroy(): void {
    this.pollSubscription?.unsubscribe();
  }

  toggle(): void {
    this.open = !this.open;
    this.error = '';
    if (this.open) this.loadNotifications();
  }

  openMeeting(notification: MeetingNotification): void {
    if (!notification.read) {
      this.meetings.markNotificationRead(notification.id).subscribe({
        next: () => {
          notification.read = true;
          this.unreadCount = Math.max(0, this.unreadCount - 1);
        },
        error: () => this.error = 'Không thể cập nhật trạng thái đã đọc.'
      });
    }
    this.open = false;
    void this.router.navigate(['/meetings'], { queryParams: { meeting: notification.meetingId } });
  }

  timeLabel(value: string): string {
    const date = new Date(value);
    const now = new Date();
    const minutes = Math.floor((now.getTime() - date.getTime()) / 60_000);
    if (minutes < 1) return 'Vừa xong';
    if (minutes < 60) return `${minutes} phút trước`;
    const time = new Intl.DateTimeFormat('vi-VN', { hour: '2-digit', minute: '2-digit' }).format(date);
    if (date.toDateString() === now.toDateString()) return `Hôm nay lúc ${time}`;
    const yesterday = new Date(now);
    yesterday.setDate(now.getDate() - 1);
    if (date.toDateString() === yesterday.toDateString()) return `Hôm qua lúc ${time}`;
    const day = new Intl.DateTimeFormat('vi-VN', { day: '2-digit', month: '2-digit' }).format(date);
    return `${day} lúc ${time}`;
  }

  private loadNotifications(): void {
    this.loading = true;
    this.meetings.getNotifications().subscribe({
      next: notifications => {
        this.notifications = notifications;
        this.loading = false;
      },
      error: () => {
        this.loading = false;
        this.error = 'Không thể tải thông báo. Vui lòng thử lại.';
      }
    });
  }

  @HostListener('document:click', ['$event'])
  closeOutside(event: MouseEvent): void {
    if (!(event.target as HTMLElement).closest('.notification-menu')) this.open = false;
  }

  @HostListener('document:keydown.escape')
  closeOnEscape(): void {
    this.open = false;
  }
}
