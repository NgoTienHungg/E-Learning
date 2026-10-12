import { Component, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth.service';

@Component({
  standalone: true,
  imports: [FormsModule, RouterLink],
  templateUrl: './admin-login.component.html',
  styleUrl: './admin-login.component.css'
})
export class AdminLoginComponent {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  username = '';
  password = '';
  error = '';
  busy = false;

  submit(): void {
    this.error = '';
    this.busy = true;
    this.auth.loginAdmin(this.username, this.password).subscribe({
      next: result => {
        this.auth.storeSession(result);
        void this.router.navigate([this.auth.getHomeRoute() ?? '/login']);
      },
      error: () => {
        this.error = 'Tên đăng nhập hoặc mật khẩu không đúng.';
        this.busy = false;
      }
    });
  }
}