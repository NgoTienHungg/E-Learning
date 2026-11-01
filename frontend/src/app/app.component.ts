import { Component } from '@angular/core';
import { NavigationEnd, Router, RouterOutlet } from '@angular/router';
import { filter } from 'rxjs';
import { HeaderComponent } from './shared/header.component';

@Component({
  selector: 'app-root',
  standalone: true,
  imports: [RouterOutlet, HeaderComponent],
  templateUrl: './app.component.html'
})
export class AppComponent {
  showHeader = true;

  constructor(router: Router) {
    router.events.pipe(filter(event => event instanceof NavigationEnd)).subscribe(event => {
      const url = event.urlAfterRedirects.split('?')[0];
      this.showHeader = !(
        url === '/login' ||
        url === '/admin/login' ||
        url === '/select-role' ||
        url.startsWith('/learn')
      );
    });
  }
}
