import { Component, inject } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth.service';

@Component({
  standalone: true,
  imports: [RouterLink],
  templateUrl: './login.component.html',
  styleUrl: './login.component.css'
})
export class LoginComponent {
  readonly auth = inject(AuthService);
  loginError = this.getLoginError(inject(ActivatedRoute).snapshot.queryParamMap.get('error'));

  private getLoginError(error: string | null): string {
    if (error === 'locked') return 'Tài khoản của bạn đã bị khóa trong hệ thống.';
    if (error === 'google') return 'Không thể đăng nhập Google. Vui lòng thử lại.';
    return '';
  }
}