import { ApplicationInitStatus } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import {
  HttpTestingController,
  provideHttpClientTesting,
  TestRequest,
} from '@angular/common/http/testing';
import { HarnessLoader } from '@angular/cdk/testing';
import { TestbedHarnessEnvironment } from '@angular/cdk/testing/testbed';
import { Router } from '@angular/router';
import { OidcSecurityService } from 'angular-auth-oidc-client';

import { App } from 'src/app/app';
import { appConfig } from 'src/app/app.config';
import { FakeOidc, TestUser } from './fake-oidc';
import csTranslations from '../../../public/i18n/cs.json';
import enTranslations from '../../../public/i18n/en.json';

type Method = 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE';

/** Čas, ve kterém testy běží (1. 12. 2026 10:00 místního času). */
const TEST_NOW = new Date(2026, 11, 1, 10, 0).getTime();

const WAIT = { timeout: 3000, interval: 20 };

const SNACK_BAR = 'simple-snack-bar .mat-mdc-snack-bar-label';

let current: TestApp | null = null;
let testIndex = 0;

/**
 * Připraví prostředí integračních testů. Volá se jednou na začátku každého souboru.
 *
 * Po každém testu ověří, že nezůstal nevyřízený požadavek a že se do konzole
 * nezapsala chyba, pokud ji test sám nevyvolal chybovou odpovědí.
 */
export function setupIntegrationTests(): void {
  beforeEach(() => {
    localStorage.clear();
    sessionStorage.clear();
    // Jazyk prohlížeče v jsdom je angličtina, testy běží česky.
    localStorage.setItem('feicargo.language', 'cs');

    // Falešné je jen datum, časovače běží skutečné. Každý test začíná o minutu později,
    // protože apiErrorInterceptor stejnou hlášku 4 s neopakuje.
    vi.useFakeTimers({ toFake: ['Date'], now: TEST_NOW + testIndex++ * 60_000 });
    vi.spyOn(console, 'error').mockImplementation(() => {});

    // jsdom ResizeObserver nemá, mapa ho potřebuje.
    vi.stubGlobal(
      'ResizeObserver',
      class {
        observe() {}
        unobserve() {}
        disconnect() {}
      },
    );
  });

  afterEach(() => {
    const app = current;
    current = null;

    try {
      app?.verify();
    } finally {
      // I po neúspěšném testu, aby nestrhl i ten následující.
      TestBed.resetTestingModule();
      vi.useRealTimers();
      vi.unstubAllGlobals();
      vi.restoreAllMocks();
    }
  });
}

/**
 * Spustí celou aplikaci se skutečnou konfigurací (`appConfig`) na dané adrese.
 * Nahrazený je jen HTTP backend a klient Keycloaku.
 */
export async function startApp(url: string, user: TestUser | null): Promise<TestApp> {
  const oidc = new FakeOidc(user);

  TestBed.configureTestingModule({
    imports: [App],
    providers: [
      ...appConfig.providers,
      provideHttpClientTesting(),
      { provide: OidcSecurityService, useValue: oidc },
    ],
  });

  const backend = TestBed.inject(HttpTestingController);
  flushTranslations(backend);
  await TestBed.inject(ApplicationInitStatus).donePromise;

  const app = new TestApp(TestBed.createComponent(App), backend, oidc);
  current = app;
  await app.goto(url);
  return app;
}

function flushTranslations(backend: HttpTestingController): void {
  backend.match((r) => r.url.endsWith('i18n/cs.json')).forEach((r) => r.flush(csTranslations));
  backend.match((r) => r.url.endsWith('i18n/en.json')).forEach((r) => r.flush(enTranslations));
}

/** Text prvku tak, jak ho vidí uživatel: bez názvů ikon a s normalizovanými mezerami. */
export function textOf(element: Element): string {
  const clone = element.cloneNode(true) as Element;
  clone.querySelectorAll('mat-icon').forEach((icon) => icon.remove());
  return (clone.textContent ?? '').replace(/\s+/g, ' ').trim();
}

/** Ovládání běžící aplikace z pohledu uživatele a serveru. */
export class TestApp {
  readonly router = TestBed.inject(Router);
  /** Harnessy Angular Materialu, hledají i v překryvných vrstvách mimo aplikaci. */
  readonly loader: HarnessLoader;

  private simulatedFailure = false;

  constructor(
    private readonly fixture: ComponentFixture<App>,
    private readonly backend: HttpTestingController,
    readonly oidc: FakeOidc,
  ) {
    this.loader = TestbedHarnessEnvironment.documentRootLoader(fixture);
  }

  get url(): string {
    return this.router.url;
  }

  async goto(url: string): Promise<void> {
    await this.router.navigateByUrl(url);
    await this.stable();
  }

  async stable(): Promise<void> {
    await this.fixture.whenStable();
  }

  // --- Server ---

  /** Počká na požadavek, aniž by na něj odpověděl. */
  async request(method: Method, url: string): Promise<TestRequest> {
    const found = await vi.waitFor(() => {
      const requests = this.backend
        .match((r) => r.method === method && r.url === url)
        .filter((r) => !r.cancelled);
      if (requests.length === 0) throw new Error(`Aplikace neposlala ${method} ${url}`);
      return requests;
    }, WAIT);

    expect(found, `počet požadavků ${method} ${url}`).toHaveLength(1);
    return found[0];
  }

  /** Počká na požadavek, odpoví na něj a vrátí ho ke kontrole. */
  async respond(method: Method, url: string, body: object | null): Promise<TestRequest> {
    const request = await this.request(method, url);
    request.flush(body);
    await this.stable();
    return request;
  }

  /** Odpoví chybou. Server posílá chyby jako prostý text. */
  async fail(method: Method, url: string, status: number, message = 'Error'): Promise<void> {
    this.simulatedFailure = true;
    const request = await this.request(method, url);
    request.flush(message, { status, statusText: 'Error' });
    await this.stable();
  }

  /** Výpadek spojení (status 0). */
  async dropConnection(method: Method, url: string): Promise<void> {
    this.simulatedFailure = true;
    const request = await this.request(method, url);
    request.error(new ProgressEvent('error'));
    await this.stable();
  }

  async loadTranslations(): Promise<void> {
    flushTranslations(this.backend);
    await this.stable();
  }

  verify(): void {
    this.backend.verify({ ignoreCancelled: true });
    if (!this.simulatedFailure) expect(console.error).not.toHaveBeenCalled();
  }

  // --- Obrazovka ---

  /** Viditelné prvky na stránce i v překryvných vrstvách (nabídky, snackbar). */
  all(selector: string, scope: ParentNode = document): HTMLElement[] {
    return Array.from(scope.querySelectorAll<HTMLElement>(selector)).filter(
      (element) => !element.closest('[hidden]'),
    );
  }

  get(selector: string, scope?: ParentNode): HTMLElement {
    const elements = this.all(selector, scope);
    expect(elements, `počet prvků ${selector}`).toHaveLength(1);
    return elements[0];
  }

  /** Texty všech prvků odpovídajících selektoru. */
  texts(selector: string, scope?: ParentNode): string[] {
    return this.all(selector, scope).map(textOf);
  }

  /** Text obsahu stránky (bez navigace). */
  get page(): string {
    return textOf(this.get('main'));
  }

  /** Hodnota řádku „popisek – hodnota“ v kartách detailu a souhrnu. */
  value(label: string): string {
    const rows = this.all('.data-list__row').filter((row) => textOf(row.children[0]) === label);
    expect(rows, `počet řádků „${label}“`).toHaveLength(1);
    return textOf(rows[0].children[1]);
  }

  /** Tabulka jako pole řádků s textem buněk podle názvu sloupce. */
  table(): Record<string, string>[] {
    return this.all('tr.mat-mdc-row').map((row) =>
      Object.fromEntries(
        Array.from(row.children).map((cell) => [
          /mat-column-(\S+)/.exec(cell.className)![1],
          textOf(cell),
        ]),
      ),
    );
  }

  buttons(name: string): HTMLButtonElement[] {
    return this.all('button, a').filter(
      (element) => textOf(element) === name || element.getAttribute('aria-label') === name,
    ) as HTMLButtonElement[];
  }

  /** Tlačítko nebo odkaz podle textu či `aria-label`. */
  button(name: string): HTMLButtonElement {
    const found = this.buttons(name);
    expect(found, `počet tlačítek „${name}“`).toHaveLength(1);
    return found[0];
  }

  async click(target: string | HTMLElement): Promise<void> {
    const element = typeof target === 'string' ? this.button(target) : target;
    expect(element.matches(':disabled'), `„${textOf(element)}“ je zablokované`).toBe(false);
    element.click();
    await this.stable();
  }

  /** Pole formuláře podle popisku. */
  field(label: string, scope?: ParentNode): HTMLElement {
    const fields = this.all('mat-form-field', scope).filter(
      (field) => textOf(field.querySelector('mat-label') ?? field).replace(/ ?\*$/, '') === label,
    );
    expect(fields, `počet polí „${label}“`).toHaveLength(1);
    return fields[0];
  }

  input(label: string, scope?: ParentNode): HTMLInputElement {
    return this.field(label, scope).querySelector('input')!;
  }

  /** Vyplní pole a opustí ho. */
  async fill(label: string, value: string, scope?: ParentNode): Promise<void> {
    await this.type(this.input(label, scope), value);
  }

  async type(input: HTMLInputElement, value: string): Promise<void> {
    input.value = value;
    input.dispatchEvent(new Event('input', { bubbles: true }));
    input.dispatchEvent(new Event('blur'));
    await this.stable();
  }

  /** Počká na snackbar a vrátí jeho text. */
  async message(): Promise<string> {
    return vi.waitFor(() => textOf(this.get(SNACK_BAR)), WAIT);
  }

  hasMessage(): boolean {
    return this.all(SNACK_BAR).length > 0;
  }
}
