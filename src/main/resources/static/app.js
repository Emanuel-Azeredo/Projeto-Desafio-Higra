/*
 * Tela do sistema Saúde da Bomba.
 * Só lê a API (/api/...) e desenha. Nenhuma regra é calculada aqui:
 * tudo vem pronto do servidor Java, para a tela e o banco mostrarem sempre a mesma coisa.
 */

const estado = {
    maquina: null,
    horas: [],
    dias: [],
    alertas: [],
    ocorrencias: [],
    confronto: null,
    regras: [],
    sinais: [],
    config: null,
    indiceHora: 0,
    graficos: {}
};

const SINAIS_DESTAQUE = ['CORRENTE_MEDIA', 'VAZAO', 'ROTACAO'];
const STATUS = {OPERANDO: 'Operando', DESLIGADA: 'Bomba desligada', SEM_DADOS: 'Sem dados'};
const TIPOS_OCORRENCIA = {
    SENSOR_TRAVADO: 'Sensor travado (baixa confiabilidade do dado)',
    FALHA_COMUNICACAO: 'Falha de comunicação (sem dados)',
    BOMBA_DESLIGADA: 'Bomba desligada (rotação zero)'
};

// ---------- utilidades ----------

const $ = (id) => document.getElementById(id);

function escapar(texto) {
    return String(texto ?? '').replace(/[&<>"']/g, (c) => (
        {'&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'}[c]));
}

function dataHora(iso) {
    if (!iso) return '—';
    return `${iso.slice(8, 10)}/${iso.slice(5, 7)} ${iso.slice(11, 16)}`;
}

function dia(iso) {
    return iso ? `${iso.slice(8, 10)}/${iso.slice(5, 7)}` : '—';
}

function numero(valor, casas = 1) {
    if (valor === null || valor === undefined) return '—';
    return valor.toLocaleString('pt-BR', {minimumFractionDigits: 0, maximumFractionDigits: casas});
}

function duracao(minutos) {
    if (minutos === null || minutos === undefined) return '—';
    const d = Math.floor(minutos / 1440);
    const h = Math.floor((minutos % 1440) / 60);
    const m = minutos % 60;
    const partes = [];
    if (d) partes.push(`${d} d`);
    if (h) partes.push(`${h} h`);
    if (m || partes.length === 0) partes.push(`${m} min`);
    return partes.join(' ');
}

function minutosEntre(inicio, fim) {
    return Math.round((new Date(fim) - new Date(inicio)) / 60000);
}

function faixaDaNota(nota) {
    if (nota === null || nota === undefined) return {classe: 'estado-neutro', texto: 'Sem nota'};
    if (nota >= 90) return {classe: 'estado-bom', texto: 'Saudável'};
    if (nota >= 70) return {classe: 'estado-atencao', texto: 'Atenção'};
    return {classe: 'estado-critico', texto: 'Crítica'};
}

function regra(codigo) {
    return estado.regras.find((r) => r.codigo === codigo);
}

function sinal(codigo) {
    return estado.sinais.find((s) => s.codigo === codigo) || {nome: codigo, unidade: ''};
}

async function api(caminho, opcoes) {
    const resposta = await fetch(caminho, opcoes);
    const corpo = await resposta.json().catch(() => null);
    if (!resposta.ok) {
        throw new Error((corpo && corpo.mensagem) || `Erro ${resposta.status}`);
    }
    if (corpo === null) {
        throw new Error(`Resposta inválida do servidor em ${caminho}`);
    }
    return corpo;
}

// ---------- carregamento ----------

async function iniciar() {
    ligarAbas();
    ligarPainel();
    ligarImportacao();
    [estado.regras, estado.config] = await Promise.all([api('/api/regras'), api('/api/configuracao')]);
    estado.sinais = estado.config.sinais;
    desenharRegras();
    await carregarListaBombas();
}

async function carregarListaBombas(preferida) {
    const maquinas = await api('/api/bombas');
    const seletor = $('bomba');
    seletor.innerHTML = maquinas.map((m) => `<option>${escapar(m)}</option>`).join('');
    $('vazio').hidden = maquinas.length > 0;
    if (maquinas.length === 0) {
        mostrarAba('dados');
        return;
    }
    estado.maquina = preferida && maquinas.includes(preferida) ? preferida : maquinas[0];
    seletor.value = estado.maquina;
    await carregarBomba();
}

async function carregarBomba() {
    const base = `/api/bombas/${encodeURIComponent(estado.maquina)}`;
    [estado.horas, estado.dias, estado.alertas, estado.ocorrencias, estado.confronto] = await Promise.all([
        api(`${base}/horas`), api(`${base}/dias`), api(`${base}/alertas`),
        api(`${base}/ocorrencias`), api(`${base}/confronto`)]);
    estado.indiceHora = ultimaHoraComNota();
    const controle = $('controleHora');
    controle.max = Math.max(estado.horas.length - 1, 0);
    controle.value = estado.indiceHora;
    desenharAtalhosEventos();
    desenharPainel();
    desenharGraficoNotaHoras();
    desenharAlertas();
    desenharConfronto();
    if ($('historico').classList.contains('ativo')) desenharHistorico();
}

function ultimaHoraComNota() {
    for (let i = estado.horas.length - 1; i >= 0; i--) {
        if (estado.horas[i].nota !== null) return i;
    }
    return Math.max(estado.horas.length - 1, 0);
}

// ---------- abas ----------

function ligarAbas() {
    document.querySelectorAll('.aba').forEach((botao) =>
        botao.addEventListener('click', () => mostrarAba(botao.dataset.aba)));
    $('bomba').addEventListener('change', async (e) => {
        estado.maquina = e.target.value;
        await carregarBomba();
    });
}

function mostrarAba(nome) {
    document.querySelectorAll('.aba').forEach((b) => b.classList.toggle('ativa', b.dataset.aba === nome));
    document.querySelectorAll('.conteudo').forEach((s) => s.classList.toggle('ativo', s.id === nome));
    if (nome === 'historico' && estado.horas.length) desenharHistorico();
}

// ---------- painel ----------

function ligarPainel() {
    $('controleHora').addEventListener('input', (e) => irParaHora(Number(e.target.value)));
    $('horaAnterior').addEventListener('click', () => irParaHora(estado.indiceHora - 1));
    $('horaSeguinte').addEventListener('click', () => irParaHora(estado.indiceHora + 1));
}

function irParaHora(indice) {
    if (!estado.horas.length) return;
    estado.indiceHora = Math.min(Math.max(indice, 0), estado.horas.length - 1);
    $('controleHora').value = estado.indiceHora;
    desenharPainel();
    atualizarDestaqueGrafico();
}

function desenharAtalhosEventos() {
    const caixa = $('atalhosEventos');
    const eventos = estado.confronto ? estado.confronto.eventos : [];
    if (!eventos.length) {
        caixa.innerHTML = '';
        return;
    }
    caixa.innerHTML = '<span>Alarmes HIGRA:</span>' + eventos.map((c, i) =>
        `<button data-i="${i}" title="${escapar(c.tipo)}">${escapar(c.codigo)} · ${dataHora(c.alarme)}</button>`
    ).join('');
    caixa.querySelectorAll('button').forEach((b) => b.addEventListener('click', () => {
        const alarme = eventos[Number(b.dataset.i)].alarme;
        const horaDoAlarme = alarme.slice(0, 13);
        const indice = estado.horas.findIndex((h) => h.inicio.slice(0, 13) === horaDoAlarme);
        irParaHora(indice > 0 ? indice - 1 : 0);
    }));
}

function desenharPainel() {
    const hora = estado.horas[estado.indiceHora];
    if (!hora) return;
    const inicio = hora.inicio;
    const horaFinal = String((Number(inicio.slice(11, 13)) + 1) % 24).padStart(2, '0');
    $('momentoTexto').textContent = `${dataHora(inicio)} às ${horaFinal}:00`;

    const faixa = faixaDaNota(hora.nota);
    const cartao = $('cartaoNota');
    cartao.className = `cartao cartao-nota ${faixa.classe}`;
    $('nota').textContent = hora.nota === null ? STATUS[hora.status] : hora.nota;
    $('faixaNota').textContent = hora.nota === null ? 'Regras não rodaram' : faixa.texto;
    $('mensagem').textContent = hora.mensagem;

    desenharConta(hora);
    desenharMedias(hora);
    desenharRegrasDaHora(hora);
}

function desenharConta(hora) {
    const motivos = $('motivos');
    if (hora.nota === null) {
        $('conta').textContent = `Sem nota: ${STATUS[hora.status].toLowerCase()}.`;
        motivos.innerHTML = `<li>${escapar(hora.mensagem)}</li>`;
        return;
    }
    const ativas = hora.regras.filter((e) => e.ativa && regra(e.codigo)?.alerta);
    const partes = ativas.map((e) => `− ${regra(e.codigo).desconto} (${e.codigo})`);
    $('conta').textContent = ativas.length
        ? `100 ${partes.join(' ')} = ${hora.nota}`
        : `100 − 0 = ${hora.nota} (nenhum alerta ativo)`;

    if (!ativas.length) {
        const normal = hora.regras.find((e) => e.ativa && regra(e.codigo) && !regra(e.codigo).alerta);
        motivos.innerHTML = normal
            ? `<li><strong>${escapar(normal.codigo)} confirmada</strong><small>${escapar(normal.motivo)}</small></li>`
            : '<li>Nenhuma regra tirou pontos nesta hora.</li>';
        return;
    }
    motivos.innerHTML = ativas.map((e) => {
        const r = regra(e.codigo);
        const detalhe = e.resultado === 'SIM'
            ? `Nesta hora: ${e.motivo}`
            : `A condição já não vale (${e.horasRecuperacao} de ${r.recuperacaoHoras} h para encerrar). Nesta hora: ${e.motivo}`;
        return `<li><span class="desconto">−${r.desconto}</span><strong>${escapar(e.codigo)} · ${escapar(r.nome)}</strong>
                <small>${escapar(detalhe)}</small></li>`;
    }).join('');
}

function desenharMedias(hora) {
    const travados = new Set(hora.sinaisNaoConfiaveis);
    const codigos = estado.sinais.map((s) => s.codigo).filter((c) => c in hora.medias);
    if (!codigos.length) {
        $('medias').innerHTML = '<span>Sem médias: a bomba não operou nesta hora.</span>';
    } else {
        const ordenados = [...SINAIS_DESTAQUE.filter((c) => codigos.includes(c)),
            ...codigos.filter((c) => !SINAIS_DESTAQUE.includes(c))];
        $('medias').innerHTML = ordenados.map((c) => {
            const s = sinal(c);
            const classes = [SINAIS_DESTAQUE.includes(c) ? 'destaque' : '', travados.has(c) ? 'travado' : ''].join(' ');
            const aviso = travados.has(c) ? ' (sensor travado)' : '';
            return `<div class="${classes}"><span>${escapar(s.nome)}${aviso}</span><strong>${numero(hora.medias[c], 2)} ${escapar(s.unidade)}</strong></div>`;
        }).join('');
    }
}

function desenharRegrasDaHora(hora) {
    $('tabelaRegrasHora').innerHTML = hora.regras.map((e) => {
        const r = regra(e.codigo) || {nome: '', persistenciaHoras: 1, recuperacaoHoras: 0, alerta: true};
        const condicao = {
            SIM: '<span class="etiqueta sim">Sim</span>',
            NAO: '<span class="etiqueta nao">Não</span>',
            SEM_DADO: '<span class="etiqueta indefinido">Não avaliada</span>'
        }[e.resultado];
        let situacao = '<span class="etiqueta indefinido">Inativa</span>';
        if (e.ativa && !r.alerta) {
            situacao = '<span class="etiqueta normal">Normal confirmado</span>';
        } else if (e.ativa && e.horasRecuperacao > 0) {
            situacao = `<span class="etiqueta recuperando">Ativa · recuperando ${e.horasRecuperacao}/${r.recuperacaoHoras} h</span>`;
        } else if (e.ativa) {
            situacao = `<span class="etiqueta ativa">Ativa · −${r.desconto}</span>`;
        }
        return `<tr><td><strong>${escapar(e.codigo)}</strong> ${escapar(r.nome)}</td><td>${condicao}</td>
                <td>${situacao}</td><td class="suave">${escapar(e.motivo)}</td></tr>`;
    }).join('');
}

// ---------- gráficos ----------

function rotulosHoras() {
    return estado.horas.map((h) => dataHora(h.inicio));
}

/** Desenha linhas verticais vermelhas nos alarmes da HIGRA. */
const pluginAlarmes = {
    id: 'alarmes',
    afterDatasetsDraw(grafico) {
        const eventos = estado.confronto ? estado.confronto.eventos : [];
        const {ctx, chartArea, scales} = grafico;
        ctx.save();
        ctx.strokeStyle = '#c0392b';
        ctx.fillStyle = '#c0392b';
        ctx.lineWidth = 1.5;
        ctx.font = '11px sans-serif';
        eventos.forEach((c) => {
            const indice = estado.horas.findIndex((h) => h.inicio.slice(0, 13) === c.alarme.slice(0, 13));
            if (indice < 0) return;
            const x = scales.x.getPixelForValue(indice);
            ctx.beginPath();
            ctx.moveTo(x, chartArea.top);
            ctx.lineTo(x, chartArea.bottom);
            ctx.stroke();
            ctx.fillText(c.codigo, x + 3, chartArea.top + 10);
        });
        ctx.restore();
    }
};

function novoGrafico(id, config) {
    if (estado.graficos[id]) estado.graficos[id].destroy();
    estado.graficos[id] = new Chart($(id), config);
    return estado.graficos[id];
}

function desenharGraficoNotaHoras() {
    const notas = estado.horas.map((h) => h.nota);
    novoGrafico('graficoNotaHoras', {
        type: 'line',
        data: {
            labels: rotulosHoras(),
            datasets: [
                {label: 'Nota da hora', data: notas, borderColor: '#0b5cad', borderWidth: 1.5,
                    pointRadius: 0, stepped: true, spanGaps: false},
                {label: 'Hora no painel', data: destaque(), borderColor: '#0f2a44', backgroundColor: '#0f2a44',
                    pointRadius: 6, showLine: false}
            ]
        },
        options: {
            animation: false,
            maintainAspectRatio: false,
            interaction: {mode: 'index', intersect: false},
            scales: {y: {min: 0, max: 100, title: {display: true, text: 'Nota'}},
                x: {ticks: {maxTicksLimit: 15}}},
            plugins: {legend: {display: false}},
            onClick: (evento, elementos, grafico) => {
                const indice = grafico.scales.x.getValueForPixel(evento.x);
                if (indice !== undefined && indice !== null) irParaHora(Math.round(indice));
            }
        },
        plugins: [pluginAlarmes]
    });
}

function destaque() {
    return estado.horas.map((h, i) => (i === estado.indiceHora ? (h.nota ?? 0) : null));
}

function atualizarDestaqueGrafico() {
    const grafico = estado.graficos.graficoNotaHoras;
    if (!grafico) return;
    grafico.data.datasets[1].data = destaque();
    grafico.update('none');
}

function desenharHistorico() {
    novoGrafico('graficoNotaDias', {
        type: 'bar',
        data: {
            labels: estado.dias.map((d) => dia(d.dia)),
            datasets: [{label: 'Nota média do dia', data: estado.dias.map((d) => d.media),
                backgroundColor: estado.dias.map((d) => corDaNota(d.media))}]
        },
        options: {animation: false, maintainAspectRatio: false, scales: {y: {min: 0, max: 100}},
            plugins: {legend: {display: false}}}
    });

    const p = estado.config.numeros;
    graficoComFaixa('graficoCorrente', 'CORRENTE_MEDIA', 'Corrente média (A)',
        p.correnteNormalMinima, p.correnteNormalMaxima, p.correnteCriticaMinima, p.correnteCriticaMaxima);
    graficoComFaixa('graficoVazao', 'VAZAO', 'Vazão (m³/h)',
        p.vazaoNormalMinima, p.vazaoNormalMaxima, p.vazaoCriticaMinima, p.vazaoCriticaMaxima);
}

function corDaNota(nota) {
    if (nota === null || nota === undefined) return '#c9d1d9';
    if (nota >= 90) return '#1f8a4c';
    if (nota >= 70) return '#d69e2e';
    return '#c0392b';
}

function graficoComFaixa(id, codigoSinal, titulo, minNormal, maxNormal, minCritico, maxCritico) {
    const valores = estado.horas.map((h) => h.medias[codigoSinal] ?? null);
    const constante = (v) => estado.horas.map(() => v);
    novoGrafico(id, {
        type: 'line',
        data: {
            labels: rotulosHoras(),
            datasets: [
                {label: titulo, data: valores, borderColor: '#0b5cad', borderWidth: 1.5, pointRadius: 0},
                {label: 'Normal máx.', data: constante(maxNormal), borderColor: 'rgba(31,138,76,.5)', borderWidth: 1,
                    pointRadius: 0, fill: '+1', backgroundColor: 'rgba(31,138,76,.12)'},
                {label: 'Normal mín.', data: constante(minNormal), borderColor: 'rgba(31,138,76,.5)', borderWidth: 1,
                    pointRadius: 0},
                {label: 'Crítico máx.', data: constante(maxCritico), borderColor: '#dd8a2b', borderDash: [6, 4],
                    borderWidth: 1, pointRadius: 0},
                {label: 'Crítico mín.', data: constante(minCritico), borderColor: '#dd8a2b', borderDash: [6, 4],
                    borderWidth: 1, pointRadius: 0}
            ]
        },
        options: {animation: false, maintainAspectRatio: false,
            interaction: {mode: 'index', intersect: false},
            scales: {x: {ticks: {maxTicksLimit: 15}}},
            plugins: {legend: {display: false}}},
        plugins: [pluginAlarmes]
    });
}

// ---------- alertas e ocorrências ----------

function desenharAlertas() {
    $('contadorAlertas').textContent = estado.alertas.length;
    $('tabelaAlertas').innerHTML = estado.alertas.map((a) => `<tr>
        <td><strong>${escapar(a.codigoRegra)}</strong> ${escapar(a.nomeRegra)}</td><td>${dataHora(a.disparo)}</td>
        <td>${a.encerramento === null ? '<span class="etiqueta ativa">Ativo</span>' : dataHora(a.encerramento)}</td>
        <td class="suave">${escapar(a.motivo)}</td></tr>`).join('')
        || '<tr><td colspan="4">Nenhum alerta.</td></tr>';

    $('contadorOcorrencias').textContent = estado.ocorrencias.length;
    $('tabelaOcorrencias').innerHTML = estado.ocorrencias.map((o) => `<tr>
        <td>${escapar(TIPOS_OCORRENCIA[o.tipo])}${o.sinal ? ` · ${escapar(sinal(o.sinal).nome)}` : ''}</td>
        <td>${dataHora(o.inicio)}</td><td>${duracao(minutosEntre(o.inicio, o.fim) + 1)}</td>
        <td class="suave">${escapar(o.descricao)}</td></tr>`).join('')
        || '<tr><td colspan="4">Nenhuma ocorrência.</td></tr>';
}

// ---------- confronto ----------

function desenharConfronto() {
    const c = estado.confronto;
    $('indPegos').textContent = c.totalEventos ? `${c.eventosPegosAntes} de ${c.totalEventos}` : '—';
    $('indAntecedencia').textContent = duracao(c.antecedenciaMediaMinutos);
    $('indFalsos').textContent = c.avisosFalsos.length;
    $('indRegras').textContent = c.numeroRegras;
    $('tabelaConfronto').innerHTML = c.eventos.map((e) => `<tr>
        <td><strong>${escapar(e.codigo)}</strong> ${escapar(e.tipo.split('(')[0].trim())}</td>
        <td>${dataHora(e.alarme)}</td>
        <td>${e.primeiroAviso ? `${escapar(e.primeiroAviso.codigoRegra)} · ${dataHora(e.primeiroAviso.disparo)}` : '<span class="etiqueta sim">Sem aviso</span>'}</td>
        <td>${e.antecedenciaMinutos === null ? '—' : duracao(e.antecedenciaMinutos)}</td></tr>`).join('')
        || '<tr><td colspan="4">A planilha não trouxe a aba "Eventos".</td></tr>';
    $('tabelaFalsos').innerHTML = c.avisosFalsos.map((a) => `<tr>
        <td>${escapar(a.codigoRegra)}</td><td>${dataHora(a.disparo)}</td><td class="suave">${escapar(a.motivo)}</td></tr>`).join('')
        || '<tr><td colspan="3">Nenhum aviso falso.</td></tr>';
}

// ---------- regras ----------

function desenharRegras() {
    $('tabelaRegras').innerHTML = estado.regras.map((r) => `<tr>
        <td><strong>${escapar(r.codigo)}</strong></td><td>${escapar(r.nome)}</td><td>${escapar(r.condicao)}</td>
        <td>${r.persistenciaHoras} h</td><td>${r.desconto ? `−${r.desconto}` : '—'}</td></tr>`).join('');
    const descontos = estado.regras.filter((r) => r.desconto > 0).map((r) => `− ${r.desconto} (${r.codigo})`);
    const t = estado.config.numeros;
    $('formulaNota').textContent = `Nota = 100 ${descontos.join(' ')}  ·  alerta encerra após ${t.recuperacaoHoras} h no normal`;
    $('listaTratamentos').innerHTML = [
        `<strong>Bomba desligada:</strong> rotação zero, a hora fica sem nota.`,
        `<strong>Sem dados:</strong> menos de ${t.minimoLeiturasPorHora} leituras na hora; não conta como normal.`,
        `<strong>Sensor travado:</strong> mesmo valor por ${t.horasSensorTravado} h; o sinal sai das regras.`
    ].map((item) => `<li>${item}</li>`).join('');
}

// ---------- importação ----------

function ligarImportacao() {
    $('formImportar').addEventListener('submit', async (e) => {
        e.preventDefault();
        const arquivo = $('arquivo').files[0];
        if (!arquivo) return;
        const botao = e.target.querySelector('button');
        const saida = $('resultadoImportacao');
        botao.disabled = true;
        saida.className = 'resultado';
        saida.textContent = 'Importando e analisando... (a planilha do desafio leva alguns segundos)';
        try {
            const dados = new FormData();
            dados.append('arquivo', arquivo);
            const r = await api('/api/importacoes', {method: 'POST', body: dados});
            saida.innerHTML = `<strong>Pronto.</strong> ${r.leituras.toLocaleString('pt-BR')} leituras e ${r.eventos} eventos de
                ${escapar(r.maquinas.join(', '))} em ${numero(r.duracaoMs / 1000)} s.` +
                (r.avisos.length ? `<ul class="lista">${r.avisos.map((a) => `<li>${escapar(a)}</li>`).join('')}</ul>` : '');
            await carregarListaBombas(r.maquinas[0]);
        } catch (erro) {
            saida.className = 'resultado erro';
            saida.textContent = erro.message;
        } finally {
            botao.disabled = false;
        }
    });

    $('botaoReprocessar').addEventListener('click', async () => {
        const saida = $('resultadoImportacao');
        if (!estado.maquina) {
            saida.textContent = 'Importe uma planilha primeiro.';
            return;
        }
        saida.className = 'resultado';
        saida.textContent = 'Rodando as regras...';
        try {
            await api(`/api/bombas/${encodeURIComponent(estado.maquina)}/reprocessar`, {method: 'POST'});
            await carregarBomba();
            saida.textContent = 'Pronto. As telas já mostram o resultado novo.';
        } catch (erro) {
            saida.className = 'resultado erro';
            saida.textContent = erro.message;
        }
    });
}

iniciar().catch((erro) => {
    $('vazio').hidden = false;
    $('vazio').textContent = `Não foi possível falar com o servidor: ${erro.message}`;
});
