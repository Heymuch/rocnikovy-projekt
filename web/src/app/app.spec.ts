import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { provideTranslateService } from '@ngx-translate/core';

import { App } from './app';
import { AuthService } from 'src/app/commons/auth/auth.service';
import { LanguageService } from 'src/app/commons/i18n/language.service';

// Navbar potřebuje přihlášení a jazyk; do testu stačí jednoduché náhrady
// místo OIDC klienta a načítání překladů.
const authServiceStub = {
  isAuthenticated: signal(false),
  isAdmin: signal(false),
  isCustomer: signal(false),
  username: signal(''),
  accountUrl: signal<string | null>(null),
  login: () => {},
  register: () => {},
  logout: () => {},
};

const languageServiceStub = {
  current: signal('cs'),
  next: signal('en'),
  toggle: () => {},
};

describe('App', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [App],
      providers: [
        provideRouter([]),
        provideTranslateService(),
        { provide: AuthService, useValue: authServiceStub },
        { provide: LanguageService, useValue: languageServiceStub },
      ],
    }).compileComponents();
  });

  it('should create the app', () => {
    const fixture = TestBed.createComponent(App);
    const app = fixture.componentInstance;
    expect(app).toBeTruthy();
  });

  it('should render layout with navbar and router outlet', async () => {
    const fixture = TestBed.createComponent(App);
    await fixture.whenStable();
    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.querySelector('app-layout app-navbar')).not.toBeNull();
    expect(compiled.querySelector('app-layout main router-outlet')).not.toBeNull();
  });
});
