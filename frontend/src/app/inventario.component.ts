import {HttpErrorResponse} from '@angular/common/http';
import {Component, OnInit, computed, inject, input, output, signal} from '@angular/core';
import {FormsModule} from '@angular/forms';
import {firstValueFrom} from 'rxjs';
import {Filtros, InventarioApi, Pagina} from './inventario.api';

const SIN_FILTROS: Filtros = {credito: '', producto: '', fecha_desde: '', fecha_hasta: ''};

@Component({
  selector: 'app-inventario-cu09',
  imports: [FormsModule],
  templateUrl: './inventario.component.html',
  styleUrl: './inventario.component.css',
})
export class InventarioComponent implements OnInit {
  private readonly api = inject(InventarioApi);
  private aplicados: Filtros = SIN_FILTROS;
  borrador: Filtros = {...SIN_FILTROS};
  readonly usuario = input<string | null>(null);
  readonly inventarioJdbc = input(false);
  readonly puedeConsultar = input(true);
  readonly puedeExportar = input(true);
  readonly saliendo = input(false);
  readonly mensajeSesion = input('');
  readonly salir = output<void>();
  readonly sesionExpirada = output<void>();
  readonly permisoDenegado = output<void>();
  readonly pagina = signal<Pagina>({filas: [], total: 0, pagina: 0, limite: 5});
  readonly cargando = signal(false);
  readonly descargando = signal(false);
  readonly consultaDisponible = signal(false);
  readonly errorFiltros = signal('');
  readonly errorConsulta = signal('');
  readonly estadoDescarga = signal('');
  readonly paginas = computed(() => Math.max(1, Math.ceil(this.pagina().total / this.pagina().limite)));
  readonly primerRegistro = computed(() => this.pagina().pagina * this.pagina().limite + 1);
  readonly ultimoRegistro = computed(() => this.primerRegistro() + this.pagina().filas.length - 1);

  ngOnInit(): void {
    if (this.puedeConsultar()) void this.cargar(SIN_FILTROS, 0);
  }

  aplicar(): void {
    const filtros = {...this.borrador, credito: this.borrador.credito.trim(), producto: this.borrador.producto.trim()};
    if (filtros.fecha_desde && filtros.fecha_hasta && filtros.fecha_desde > filtros.fecha_hasta) {
      this.errorFiltros.set('La fecha desde debe ser anterior o igual a la fecha hasta.');
      return;
    }
    this.errorFiltros.set('');
    if (this.puedeConsultar()) {
      void this.cargar(filtros, 0);
    } else {
      this.aplicados = filtros;
      this.estadoDescarga.set('Filtros aplicados.');
    }
  }

  restablecer(): void {
    this.borrador = {...SIN_FILTROS};
    this.aplicar();
  }

  cambiarPagina(pagina: number): void {
    void this.cargar(this.aplicados, pagina);
  }

  async descargar(): Promise<void> {
    if (!this.puedeExportar() || this.cargando() || this.descargando()
      || (this.puedeConsultar() && !this.consultaDisponible())) return;
    this.descargando.set(true);
    this.estadoDescarga.set('Preparando Excel…');
    try {
      const archivo = await firstValueFrom(this.api.excel(this.aplicados));
      const url = URL.createObjectURL(archivo);
      const enlace = document.createElement('a');
      enlace.href = url;
      enlace.download = 'Inventario_Pagares_COMFANDI.xlsx';
      enlace.click();
      setTimeout(() => URL.revokeObjectURL(url), 1000);
      this.estadoDescarga.set('Descarga iniciada.');
    } catch (error) {
      this.notificarBloqueo(error);
      this.estadoDescarga.set('No se pudo descargar el Excel. Vuelve a intentarlo.');
    } finally {
      this.descargando.set(false);
    }
  }

  private async cargar(filtros: Filtros, pagina: number): Promise<void> {
    if (this.cargando() || this.descargando()) return;
    this.cargando.set(true);
    this.errorConsulta.set('');
    this.estadoDescarga.set('');
    try {
      this.pagina.set(await firstValueFrom(this.api.listar(filtros, pagina, this.pagina().limite)));
      this.aplicados = filtros;
      this.consultaDisponible.set(true);
    } catch (error) {
      this.notificarBloqueo(error);
      this.consultaDisponible.set(false);
      this.errorConsulta.set('No se pudo consultar el inventario. Vuelve a aplicar los filtros.');
    } finally {
      this.cargando.set(false);
    }
  }

  private notificarBloqueo(error: unknown): void {
    if (!(error instanceof HttpErrorResponse)) return;
    if (error.status === 401) this.sesionExpirada.emit();
    if (error.status === 403) this.permisoDenegado.emit();
  }
}
