import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { UpperCasePipe } from '@angular/common';
import { RouterLink, RouterLinkActive } from '@angular/router';
import { MatButton, MatIconButton } from '@angular/material/button';
import { MatIcon } from '@angular/material/icon';
import { TranslatePipe } from '@ngx-translate/core';
import { OidcSecurityService } from 'angular-auth-oidc-client';
import { AuthService } from 'src/app/commons/auth/auth.service';
import { LanguageService } from 'src/app/commons/i18n/language.service';
import { ThemeService } from 'src/app/commons/theme/theme.service';

@Component({
  selector: 'app-navbar',
  imports: [
    MatButton,
    MatIconButton,
    MatIcon,
    RouterLink,
    RouterLinkActive,
    TranslatePipe,
    UpperCasePipe
  ],
  templateUrl: './navbar.html',
  styleUrl: './navbar.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Navbar {

  readonly #authService = inject(AuthService);
  readonly #securityService = inject(OidcSecurityService);

  protected readonly language = inject(LanguageService);
  protected readonly theme = inject(ThemeService);

  readonly isAdmin = this.#authService.isAdmin;
  readonly isCustomer = this.#authService.isCustomer;
  readonly isAuthenticated = this.#authService.isAuthenticated;
  readonly username = this.#authService.username;

  readonly isMenuOpen = signal(false);

  toggleMenu(): void {
    this.isMenuOpen.update((open) => !open);
  }

  closeMenu(): void {
    this.isMenuOpen.set(false);
  }

  login(): void {
    this.closeMenu();
    this.#securityService.authorize();
  }

  logout(): void {
    this.closeMenu();
    this.#authService.logout();
  }
}
