package cl.duoc.eventos.controller;

import cl.duoc.eventos.dto.CompraRequest;
import cl.duoc.eventos.dto.ResumenCompraResponse;
import cl.duoc.eventos.service.CompraService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/compras")
public class CompraController {

    private final CompraService service;

    public CompraController(CompraService service) {
        this.service = service;
    }

    /** S1: compra de entradas; responde con el resumen de compra. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ResumenCompraResponse comprar(@Valid @RequestBody CompraRequest req) {
        return ResumenCompraResponse.from(service.comprar(req));
    }

    @GetMapping
    public List<ResumenCompraResponse> listar() {
        return service.listar().stream().map(ResumenCompraResponse::from).toList();
    }

    @GetMapping("/{numeroResumen}")
    public ResumenCompraResponse obtener(@PathVariable Long numeroResumen) {
        return ResumenCompraResponse.from(service.obtener(numeroResumen));
    }

    /** Corrige los datos de una compra en la BD (luego se puede regenerar el archivo en S3 con PUT). */
    @PutMapping("/{numeroResumen}")
    public ResumenCompraResponse actualizar(@PathVariable Long numeroResumen, @Valid @RequestBody CompraRequest req) {
        return ResumenCompraResponse.from(service.actualizar(numeroResumen, req));
    }
}
