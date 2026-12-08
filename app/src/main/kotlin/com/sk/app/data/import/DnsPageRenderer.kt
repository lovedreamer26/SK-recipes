package com.sk.app.data.import

import android.content.Context

/**
 * Рендерер страниц DNS.
 *
 * Обычный HTTP-запрос к DNS возвращает отказ, поэтому карточка читается
 * браузерным движком — как её видит обычный браузер на телефоне.
 *
 * Десктопный User-Agent DNS не принимает: страница отдаёт проверочную
 * заглушку, поэтому используется мобильный.
 *
 * Полный список характеристик DNS подгружает скриптом страницы: он забирает
 * его отдельным запросом и вставляет в карточку. Поэтому странице даётся
 * больше времени на дорисовку, а собранный блок характеристик попадает в
 * подсказки — если запрос площадки не прошёл, характеристики догружаются
 * отдельным обращением (см. [DnsAdapter]).
 */
class DnsPageRenderer(context: Context) : BrowserPageRenderer(context) {

    override val hintsScript: String = HINTS_SCRIPT

    /** DNS догружает характеристики отдельным запросом — странице нужно время. */
    override val settleDelayMs: Long = 6_000L

    companion object {
        /**
         * Подсказки карточки DNS: видимый текст, мета-теги, JSON-LD,
         * фотографии товара, цена, короткие характеристики, полный блок
         * характеристик, гарантия и код товара.
         */
        private val HINTS_SCRIPT = """
            (function(){try{
            var metas={};var ms=document.querySelectorAll('meta');
            for(var i=0;i<ms.length;i++){var m=ms[i];
            var k=m.getAttribute('property')||m.getAttribute('name')||m.getAttribute('itemprop');
            if(k&&m.getAttribute('content')){metas[k.toLowerCase()]=m.getAttribute('content');}}
            var jsonLd=[];var ls=document.querySelectorAll('script[type="application/ld+json"]');
            for(var j=0;j<ls.length&&jsonLd.length<6;j++){jsonLd.push(ls[j].textContent||'');}
            function isDnsImage(s){if(!s||s.indexOf('http')!==0)return false;
            if(s.indexOf('dns-shop.ru')<0)return false;
            var l=s.toLowerCase();
            if(l.indexOf('/static/')>=0)return false;
            if(l.indexOf('.svg')>=0)return false;
            if(l.indexOf('logo')>=0)return false;
            return l.indexOf('thumb/')>=0||l.indexOf('original/')>=0||l.indexOf('big/')>=0;}
            var images=[];var is=document.querySelectorAll('img');
            for(var q=0;q<is.length&&images.length<30;q++){
            var s=is[q].currentSrc||is[q].src||is[q].getAttribute('data-src')||'';
            if(isDnsImage(s)){images.push(s);}}
            var priceText='';var p=document.querySelector('.product-buy__price');
            if(p){priceText=(p.innerText||p.textContent||'').replace(/\u00A0/g,' ').slice(0,60);}
            var charsUrl='';var ch=document.querySelector('#product-card-characteristics');
            if(ch){charsUrl=ch.getAttribute('data-url')||'';}
            var charsHtml='';var chb=document.getElementById('product-card-characteristics');
            if(chb){charsHtml=chb.innerHTML||'';}
            var warranty='';var ws=document.querySelectorAll('.product-warranty');
            for(var w=0;w<ws.length;w++){var wt=(ws[w].textContent||'').replace(/\s+/g,' ').trim();
            if(wt){warranty=wt;break;}}
            var code='';var cd=document.querySelector('.product-card-top__code');
            if(cd){code=(cd.textContent||'').replace(/\s+/g,' ').trim();}
            var specs=[];var sps=document.querySelectorAll('.product-card-top__specs-item');
            for(var sp=0;sp<sps.length&&sp<60;sp++){
            var ti=sps[sp].querySelector('.product-card-top__specs-item-title');
            var co=sps[sp].querySelector('.product-card-top__specs-item-content');
            if(ti&&co){var tv=(ti.textContent||'').trim();var cv=(co.getAttribute('title')||co.textContent||'').trim();
            if(tv&&cv){specs.push([tv,cv]);}}}
            var title=document.title||'';var h1='';var hs=document.querySelectorAll('h1');
            if(hs.length>0){h1=(hs[0].innerText||'').trim();}
            var text=document.body?document.body.textContent:'';
            return JSON.stringify({text:text.slice(0,8000),title:title,h1:h1,metas:metas,
            jsonLd:jsonLd,images:images,priceText:priceText,charsUrl:charsUrl,charsHtml:charsHtml,
            warranty:warranty,code:code,specs:specs});
            }catch(e){return JSON.stringify({text:''});}})()
        """.trimIndent()
    }
}
