import { Component, OnInit, inject } from '@angular/core';
import { AuthService } from '../../core/auth.service';

@Component({
  standalone: true,
  templateUrl: './google-callback.component.html',
  styleUrl: '../callback/google-callback.component.css'
})
export class GoogleCallbackComponent implements OnInit {
  private readonly auth = inject(AuthService);

  ngOnInit(): void {
    this.auth.handleGoogleCallback();
  }
}