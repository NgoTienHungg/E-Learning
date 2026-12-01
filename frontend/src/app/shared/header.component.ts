import { Component, HostListener, OnInit, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { NavigationEnd, Router, RouterLink, RouterLinkActive } from '@angular/router';
import { filter } from 'rxjs';
import { AuthService } from '../core/auth.service';
import { UserProfile, UserService } from '../core/user.service';
import { NotificationBellComponent } from './components/notification-bell/notification-bell.component';

@Component({
  selector: 'app-header',
  standalone: true,
  imports: [FormsModule, RouterLink, RouterLinkActive, NotificationBellComponent],
  templateUrl: './header.component.html',
  styleUrl: './header.component.css'
})
export class HeaderComponent implements OnInit {
  readonly auth = inject(AuthService);
  private readonly users = inject(UserService);
  private readonly router = inject(Router);
  menuOpen = false;
  profileOpen = false;
  profileLoading = false;
  profileSaving = false;
  profileError = '';
  profileSuccess = '';
  profile: UserProfile | null = null;
  fullName = '';

  ngOnInit(): void {
    this.auth.authStateChanged.subscribe(isAuth => {
      if (isAuth) {
        this.loadProfile();
      } else {
        this.profile = null;
        this.fullName = '';
      }
    });

    this.router.events.pipe(
      filter(event => event instanceof NavigationEnd)
    ).subscribe(() => {
      if (this.auth.isAuthenticated() && !this.profile) {
        this.loadProfile();
      }
    });

    if (this.auth.isAuthenticated()) {
      this.loadProfile();
    }
  }

  loadProfile(): void {
    this.users.getMyProfile().subscribe({
      next: profile => {
        this.profile = profile;
        this.fullName = profile.fullName;
      },
      error: () => undefined
    });
  }

  get userInitial(): string {
    if (this.profile?.fullName) {
      return this.profile.fullName.trim().charAt(0).toUpperCase();
    }
    return 'U';
  }

  get homeRoute(): string {
    const role = this.auth.getRole();
    if (role === 'ADMIN') return '/admin/dashboard';
    if (role === 'TEACHER') return '/teacher/dashboard';
    return '/courses';
  }

  @HostListener('document:click', ['$event'])
  closeMenu(event: MouseEvent): void {
    if (!(event.target as HTMLElement).closest('.account-menu')) this.menuOpen = false;
  }

  openProfile(): void {
    this.menuOpen = false;
    this.profileOpen = true;
    this.profileLoading = true;
    this.profileError = '';
    this.profileSuccess = '';
    this.users.getMyProfile().subscribe({
      next: profile => {
        this.profile = profile;
        this.fullName = profile.fullName;
        this.profileLoading = false;
      },
      error: () => {
        this.profileError = 'Không thể tải thông tin cá nhân. Vui lòng thử lại.';
        this.profileLoading = false;
      }
    });
  }

  closeProfile(): void {
    this.profileOpen = false;
    this.profileError = '';
    this.profileSuccess = '';
  }

  saveProfile(): void {
    if (this.profileSaving || !this.fullName.trim()) return;
    this.profileSaving = true;
    this.profileError = '';
    this.profileSuccess = '';
    this.users.updateMyProfile(this.fullName.trim()).subscribe({
      next: profile => {
        this.profile = profile;
        this.fullName = profile.fullName;
        this.profileSuccess = 'Thông tin cá nhân đã được cập nhật.';
        this.profileSaving = false;
      },
      error: () => {
        this.profileError = 'Không thể cập nhật thông tin. Vui lòng thử lại.';
        this.profileSaving = false;
      }
    });
  }

  uploadAvatar(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    input.value = '';
    if (!file) return;

    this.profileError = '';
    this.profileSuccess = '';
    this.users.uploadMyAvatar(file).subscribe({
      next: profile => {
        this.profile = profile;
        this.profileSuccess = 'Ảnh đại diện đã được cập nhật.';
      },
      error: () => {
        this.profileError = 'Không thể tải ảnh. Chỉ nhận PNG, JPEG hoặc WebP tối đa 5 MB.';
      }
    });
  }

  @HostListener('document:keydown.escape')
  closeProfileOnEscape(): void {
    if (this.profileOpen) this.closeProfile();
    this.menuOpen = false;
  }
}
