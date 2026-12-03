import {HttpClient, HttpErrorResponse, HttpHeaders} from '@angular/common/http';
import {Component, inject, signal} from '@angular/core';
import {FormsModule} from '@angular/forms';
import {firstValueFrom} from 'rxjs';
import {InventarioComponent} from './inventario.component';

interface EstadoSesion {
  modo: 'sintetico' | 'microad';
  usuario: string | null;
  csrfToken: string | null;
  csrfHeader: string | null;
  inventarioJdbc: boolean;
  puedeConsultar: boolean;
  puedeExportar: boolean;
}

@Component({
  selector: 'app-piloto',
  imports: [FormsModule, InventarioComponent],
  templateUrl: './app.component.html',
  styleUrl: './app.component.css',
})
export class AppComponent {
  private readonly http = inject(HttpClient);
  readonly estado = signal<EstadoSesion | null>(null);
  readonly demoAbierta = signal(false);
  readonly cargando = signal(true);
  readonly enviando = signal(false);
  readonly mensaje = signal('');
  usuario = '';
  password = '';

  constructor() {
    void this.consultarSesion();
  }

  async entrar(): Promise<void> {
    const estado = this.estado();
    if (!estado || this.enviando() || !this.usuario.trim() || !this.password) return;
    if (location.protocol !== 'https:') {
      this.password = '';
      this.mensaje.set('Abre Gestión de Reportes mediante HTTPS para iniciar sesión con tu cuenta corporativa.');
      return;
    }

    this.enviando.set(true);
    this.mensaje.set('');
    try {
      await firstValueFrom(this.http.post<void>('/api/auth/login', {
        usuario: this.usuario.trim(), password: this.password,
      }, {headers: this.cabeceraCsrf(estado)}));
      await this.consultarSesion();
      this.usuario = '';
    } catch (error) {
      if (error instanceof HttpErrorResponse && error.status === 401) {
        this.mensaje.set('Revisa el usuario y la contraseña e inténtalo de nuevo.');
      } else if (error instanceof HttpErrorResponse && error.status === 403) {
        this.mensaje.set('Vuelve a intentar el inicio de sesión.');
      } else {
        this.mensaje.set('No se pudo verificar el acceso corporativo. Inténtalo de nuevo.');
      }
      await this.consultarSesion(false);
    } finally {
      this.password = '';
      this.enviando.set(false);
    }
  }

  async salir(): Promise<void> {
    const estado = this.estado();
    if (estado?.modo === 'sintetico') {
      this.demoAbierta.set(false);
      return;
    }
    if (!estado || this.enviando()) return;

    this.enviando.set(true);
    this.mensaje.set('');
    try {
      await firstValueFrom(this.http.post<void>('/api/auth/logout', null, {headers: this.cabeceraCsrf(estado)}));
      this.estado.set(null);
      await this.consultarSesion();
    } catch {
      this.mensaje.set('No se pudo confirmar el cierre de sesión. Inténtalo de nuevo.');
      await this.consultarSesion(false);
    } finally {
      this.enviando.set(false);
    }
  }

  sesionExpirada(): void {
    this.demoAbierta.set(false);
    this.estado.set(null);
    this.mensaje.set('La sesión terminó. Vuelve a iniciar sesión.');
    void this.consultarSesion(false);
  }

  permisosCambiaron(): void {
    this.mensaje.set('Tu cuenta no tiene permiso para esa operación.');
    void this.consultarSesion(false);
  }

  async consultarSesion(mostrarError = true): Promise<void> {
    this.cargando.set(true);
    try {
      this.estado.set(await firstValueFrom(this.http.get<EstadoSesion>('/api/auth/session')));
    } catch {
      this.estado.set(null);
      if (mostrarError) this.mensaje.set('No se pudo cargar el acceso a Gestión de Reportes.');
    } finally {
      this.cargando.set(false);
    }
  }

  private cabeceraCsrf(estado: EstadoSesion): HttpHeaders {
    return estado.csrfHeader && estado.csrfToken
      ? new HttpHeaders().set(estado.csrfHeader, estado.csrfToken)
      : new HttpHeaders();
  }
}
