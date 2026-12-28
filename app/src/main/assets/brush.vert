#version 300 es
precision highp float;
layout(location=0) in vec2 xy;
layout(location=1) in vec3 attribs;
uniform vec2 doc,origin;
uniform float detail;
out vec3 hair;
out vec2 pos;
void main(){pos=xy;hair=attribs;gl_Position=vec4((xy/doc-origin)*(1.+detail)*2.-1.,0.,1.);}
