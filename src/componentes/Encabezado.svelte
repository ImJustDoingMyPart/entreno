<script lang="ts">
  // El encabezado de una pantalla: el título y sus acciones en la misma fila.
  import type { Snippet } from 'svelte';

  let { titulo, children }: { titulo: string; children?: Snippet } = $props();
</script>

<header class="fila">
  <h1 class="crece">{titulo}</h1>
  {@render children?.()}
</header>

<style>
  header {
    min-block-size: var(--sp-16);
  }
</style>
