import { Component, inject } from '@angular/core';
import { DatePipe } from '@angular/common';
import { UserPage, UserProfile, UserService } from '../../../core/user.service';

@Component({
  standalone: true,
  imports: [DatePipe],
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
}
