import { Injectable, inject, signal } from '@angular/core';
import { DOCUMENT } from '@angular/common';

export type Theme = 'light' | 'dark';

@Injectable({
  providedIn: 'root'
})
export class ThemeService {

  readonly #document = inject(DOCUMENT);

  readonly #storageKey = 'theme';

  readonly #theme = signal<Theme>('light');

  readonly theme = this.#theme.asReadonly();

  constructor() {
    const savedTheme = localStorage.getItem(this.#storageKey);

    this.setTheme(savedTheme === 'dark' ? 'dark' : 'light');
  }

  toggle(): void {
    this.setTheme(
      this.#theme() === 'light' ? 'dark' : 'light'
    );
  }

  setTheme(theme: Theme): void {
    this.#theme.set(theme);

    this.#document.documentElement.style.colorScheme = theme;

    localStorage.setItem(this.#storageKey, theme);
  }
}
