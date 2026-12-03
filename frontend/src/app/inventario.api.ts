import {HttpClient, HttpParams} from '@angular/common/http';
import {inject, Injectable} from '@angular/core';

export interface Filtros {
  credito: string;
  producto: string;
  fecha_desde: string;
  fecha_hasta: string;
}

export interface Pagare {
  credito: string;
  grupo: string | null;
  producto: string;
  nit: string;
  nombre: string | null;
  fechaDesembolso: string | null;
  garantia: string | null;
  placa: string | null;
}

export interface Pagina {
  filas: Pagare[];
  total: number;
  pagina: number;
  limite: number;
}

@Injectable({providedIn: 'root'})
export class InventarioApi {
  private readonly http = inject(HttpClient);
  private readonly ruta = '/api/cu-09';

  listar(filtros: Filtros, pagina: number, limite: number) {
    const params = this.parametros(filtros).set('pagina', pagina).set('limite', limite);
    return this.http.get<Pagina>(this.ruta, {params});
  }

  excel(filtros: Filtros) {
    return this.http.get(`${this.ruta}/excel`, {params: this.parametros(filtros), responseType: 'blob'});
  }

  private parametros(filtros: Filtros): HttpParams {
    return new HttpParams({fromObject: Object.fromEntries(Object.entries(filtros).filter(([, valor]) => valor))});
  }
}
