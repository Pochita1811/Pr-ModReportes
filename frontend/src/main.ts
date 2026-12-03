import {provideHttpClient} from '@angular/common/http';
import {bootstrapApplication} from '@angular/platform-browser';
import {InventarioComponent} from './app/inventario.component';

bootstrapApplication(InventarioComponent, {providers: [provideHttpClient()]}).catch(console.error);
