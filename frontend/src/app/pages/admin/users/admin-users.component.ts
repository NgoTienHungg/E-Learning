import { Component, inject } from '@angular/core';
import { DatePipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { AccountStatus, UserPage, UserProfile, UserService } from '../../../core/user.service';

@Component({
  standalone: true,
  imports: [DatePipe, FormsModule],
  templateUrl: './admin-users.component.html',
  styleUrl: './admin-users.component.css'
})
export class AdminUsersComponent {
  private readonly usersService = inject(UserService);

  users: UserProfile[] = [];
  page = 0;
  readonly pageSize = 10;
  totalPages = 0;
  totalItems = 0;
  loading = true;
  error = '';
  actionError = '';
  actionSuccess = '';
  updatingUserIds = new Set<string>();
  passwordTarget: UserProfile | null = null;
  newAdminPassword = '';
  confirmAdminPassword = '';
  passwordError = '';
  passwordChanging = false;

  constructor() {
    this.loadUsers();
  }

  loadUsers(): void {
    this.loading = true;
    this.error = '';
    this.usersService.getUsers(this.page, this.pageSize).subscribe({
      next: (result: UserPage) => {
        this.users = result.users;
        this.totalPages = result.totalPages;
        this.totalItems = result.totalItems;
        this.loading = false;
      },
      error: () => {
        this.error = 'Không thể tải danh sách người dùng. Vui lòng thử lại.';
        this.loading = false;
      }
    });
  }

  changePage(page: number): void {
    if (page < 0 || page >= this.totalPages || page === this.page) return;
    this.page = page;
    this.loadUsers();
  }

  displayRole(role: string): string {
    return role || 'Chưa chọn vai trò';
  }

  toggleAccountStatus(user: UserProfile): void {
    if (this.updatingUserIds.has(user.id)) return;

    const isLocking = user.accountStatus !== 'LOCKED';
    if (user.role === 'ADMIN' && isLocking) return;

    const accountStatus: AccountStatus = isLocking ? 'LOCKED' : 'ACTIVE';
    const prompt = isLocking
      ? `Bạn có chắc muốn khóa tài khoản "${user.fullName}" (${user.username}) không?`
      : `Bạn có chắc muốn mở tài khoản "${user.fullName}" (${user.username}) không?`;
    if (!window.confirm(prompt)) return;

    this.actionError = '';
    this.actionSuccess = '';
    this.updatingUserIds.add(user.id);
    this.usersService.updateAccountStatus(user.id, accountStatus).subscribe({
      next: updatedUser => {
        this.users = this.users.map(current => current.id === updatedUser.id
          ? { ...current, accountStatus: updatedUser.accountStatus }
          : current);
        this.updatingUserIds.delete(user.id);
      },
      error: () => {
        this.actionError = `Không thể ${accountStatus === 'LOCKED' ? 'khóa' : 'mở'} tài khoản ${user.username}. Vui lòng thử lại.`;
        this.updatingUserIds.delete(user.id);
      }
    });
  }

  openAdminPasswordDialog(user: UserProfile): void {
    this.passwordTarget = user;
    this.newAdminPassword = '';
    this.confirmAdminPassword = '';
    this.passwordError = '';
  }

  closeAdminPasswordDialog(): void {
    if (this.passwordChanging) return;
    this.passwordTarget = null;
    this.newAdminPassword = '';
    this.confirmAdminPassword = '';
    this.passwordError = '';
  }

  changeAdminPassword(): void {
    const user = this.passwordTarget;
    if (!user || this.passwordChanging) return;

    if (this.newAdminPassword.length < 8 || this.newAdminPassword.length > 72) {
      this.passwordError = 'Mật khẩu mới phải có từ 8 đến 72 ký tự.';
      return;
    }
    if (this.newAdminPassword !== this.confirmAdminPassword) {
      this.passwordError = 'Mật khẩu xác nhận không khớp.';
      return;
    }

    this.passwordError = '';
    this.actionError = '';
    this.actionSuccess = '';
    this.passwordChanging = true;
    this.usersService.updateAdminPassword(user.id, this.newAdminPassword).subscribe({
      next: () => {
        this.passwordChanging = false;
        this.passwordTarget = null;
        this.newAdminPassword = '';
        this.confirmAdminPassword = '';
        this.actionSuccess = `Đã đổi mật khẩu cho tài khoản ${user.username}.`;
      },
      error: () => {
        this.passwordChanging = false;
        this.passwordError = 'Không thể đổi mật khẩu. Vui lòng thử lại.';
      }
    });
  }
}
